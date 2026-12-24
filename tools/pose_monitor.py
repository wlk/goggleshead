#!/usr/bin/env python3
"""Show the head poses shramko-goggles-link publishes, to check rate and axis signs.

Listens where Minecraft would (127.0.0.1:4242), so close Minecraft (or change the port) first.
Turn your head right: yaw should grow. Look up: pitch should grow. Tilt right: roll should grow.
If an axis moves the other way, turn on its "Invert" setting (yawInvert / pitchInvert / rollInvert in
config/goggleshead.json).
"""
import argparse
import socket
import sys
import time

from opentrack_udp import DEFAULT_HOST, DEFAULT_PORT, PACKET, port, socket_family


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument('--host', default=DEFAULT_HOST, help='address to listen on (default 127.0.0.1)')
    p.add_argument('--port', type=port, default=DEFAULT_PORT, help='UDP port (default 4242)')
    args = p.parse_args(argv)

    try:
        sock = socket.socket(socket_family(args.host), socket.SOCK_DGRAM)
    except OSError as e:
        print(f'Cannot listen on udp://{args.host}:{args.port}: {e}', file=sys.stderr)
        return 1
    try:
        sock.bind((args.host, args.port))
    except OSError as e:
        sock.close()
        print(f'Cannot listen on udp://{args.host}:{args.port}: {e}. Is Minecraft or opentrack using it?',
              file=sys.stderr)
        return 1
    sock.settimeout(1.0)
    print(f'Listening on udp://{args.host}:{args.port}. Ctrl+C to stop.')

    window_start, window_count, bad = time.monotonic(), 0, 0
    yaw = pitch = roll = 0.0
    try:
        while True:
            try:
                data, sender = sock.recvfrom(512)
            except socket.timeout:
                print('\rno packets for 1 s - is shramko-goggles-link streaming with head tracking on?   ',
                      end='', flush=True)
                continue
            if len(data) != PACKET.size:
                bad += 1
                continue
            _x, _y, _z, yaw, pitch, roll = PACKET.unpack(data)
            window_count += 1
            elapsed = time.monotonic() - window_start
            if elapsed >= 0.25:
                rate = window_count / elapsed
                print(f'\r{rate:6.1f} Hz  yaw {yaw:8.2f}  pitch {pitch:8.2f}  roll {roll:8.2f}'
                      f'  bad {bad}  from {sender[0]}   ', end='', flush=True)
                window_start, window_count = time.monotonic(), 0
    except KeyboardInterrupt:
        print()
        return 0
    finally:
        sock.close()


if __name__ == '__main__':
    sys.exit(main())
