# How shramko-goggles-link publishes head tracking

The mod accepts the generic [opentrack](https://github.com/opentrack/opentrack) "UDP over network"
format from any tracker (the packet layout is in *Stage 2* below; the README lists
supported trackers). This page covers one example in depth: DJI Goggles 3. The mod does not talk to
the goggles; it consumes the head pose that
[shramko-goggles-link](https://github.com/AndriiShramko/shramko-goggles-link) already forwards for
opentrack. This page records what that tool sends, with
the source lines it was read from (upstream commit `82e70b0`, 2026-12-04), so the mod can be
checked against it when upstream changes.

## Data path

```
DJI Goggles 3 IMU (MCU quaternion, ~100 Hz)
  -> Eyepiece receiver running in the goggles (natartos mod, headtrack.c)
  -> EP_POSE messages on the Eyepiece TCP link, 127.0.0.1:42420, carried over USB by `adb forward`
  -> eyepiece-pc/eyepiece_pc.py  reader_loop() -> ep.parse_pose() -> OpentrackForwarder.send()
  -> UDP datagram to 127.0.0.1:4242          <- this mod listens here
```

Head tracking is requested by the PC: when `eyepiece_pc.py` runs with `--headtrack` it sends
`EP_CTRL` op `EP_OP_HEADTRACK (3)` with argument `1` right after connecting
(`eyepiece_pc.py` `session()`). All launchers pass `--headtrack` (`shramko_goggles_link.py`
`stream_args`, `mac/goggles_link_mac.py`, `linux/goggles_link_linux.py`), so with the normal
launcher head tracking is always on.

## Stage 1: goggles -> PC (Eyepiece protocol, `eyepiece-pc/ep_protocol.py`)

Every message has an 8-byte little-endian header `struct '<BBBBI'`:

| Field | Type | Value |
|---|---|---|
| magic0, magic1 | u8, u8 | `'E'`, `'P'` |
| type | u8 | `0x81` = `EP_POSE` |
| flags | u8 | 0 |
| length | u32 | payload length (20 for a pose) |

`EP_POSE` payload, `struct '<QfffBBH'` (20 bytes):

| Field | Type | Meaning |
|---|---|---|
| `t_dev_us` | u64 | goggles clock, microseconds |
| `yaw`, `pitch`, `roll` | f32 | degrees |
| `active` | u8 | parsed but never used on the PC |
| `source` | u8 | parsed but never used on the PC |
| reserved | u16 | |

## Stage 2: PC -> opentrack (what this mod receives)

`OpentrackForwarder.send()` in `eyepiece-pc/eyepiece_pc.py`:

```python
pkt = struct.pack('<6d', 0.0, 0.0, 0.0, pose['yaw'], pose['pitch'], pose['roll'])
self.sock.sendto(pkt, ('127.0.0.1', port))      # port = --opentrack-port, default 4242
```

| Property | Value |
|---|---|
| Transport | UDP, one datagram per `EP_POSE`, fire-and-forget |
| Destination | `127.0.0.1` only (hard-coded), port `--opentrack-port` (default `4242`, `0` disables) |
| Size | exactly 48 bytes |
| Layout | 6 x little-endian IEEE-754 double: `x, y, z, yaw, pitch, roll` |
| Position | `x = y = z = 0` always (the goggles only report orientation) |
| Units | degrees (float32 from the goggles widened to float64) |
| Rate | ~100 Hz while streaming (upstream docs; not measured on the PC upstream) |
| Header, sequence number, timestamp | none; `t_dev_us`, `active`, `source` are dropped |
| When streaming stops | packets simply stop; there is no "lost tracking" message |

This is opentrack's standard "UDP over network" input format, which is why the mod can also be fed
by opentrack itself or by any other tool that speaks it.

### Angle conventions

Upstream's own consumers of the pose (the head-tracked pan `PanController` and the 360 video
player `eyepiece-pc/vr360/view_math.py`) assume:

- `yaw > 0`: head turns **right**
- `pitch > 0`: head looks **up**
- `roll > 0`: head tilts to the **right shoulder** (clockwise as seen by the wearer)

Upstream marks these signs as *not verified live* (`docs/wip/train-plan/t5-a-player360.md`,
"Sign conventions of yaw/pitch/roll from the goggles ... not checked"), and `PanController` has
`--pan-invert-yaw` / `--pan-invert-pitch` switches. The mod therefore lets you invert each axis
and choose which head axis drives it (`yawInvert`, `yawSource`, ...); `tools/pose_monitor.py`
shows the live values so you can check each axis.

### Reference ("straight ahead")

The angles are the goggles' absolute orientation. Upstream never sends `EP_OP_RECENTER` and does
not zero the pose; its own consumers take the first sample as "straight ahead" and offer a recentre
key. The mod does the same: first pose = centre, **R** = recentre.

## Consequences for the mod

- Listen on `127.0.0.1:4242`; nothing else is needed on the goggles side.
- Accept only 48-byte packets with finite values; ignore anything else.
- Keep only the newest pose; treat the pose as lost after `timeoutMs` without packets.
- Unwrap yaw across +-180 degrees so a full turn on a swivel chair keeps turning the player.
- Only one program can own UDP port 4242: run either opentrack or Minecraft with this mod on it
  (or chain them, see the README).
