#!/usr/bin/env python3
"""Pretend to be shramko-goggles-link: stream head poses to Minecraft without goggles.

Sends the exact packet shramko-goggles-link's OpentrackForwarder sends:
48 bytes = struct.pack('<6d', x, y, z, yaw, pitch, roll), degrees, to 127.0.0.1:4242.

Examples:
    python3 tools/fake_goggles.py                     # slow left-right sweep, 100 Hz
    python3 tools/fake_goggles.py --pattern nod       # look up and down
    python3 tools/fake_goggles.py --pattern still --yaw 30 --pitch 10
"""
import argparse
import ipaddress
import math
import socket
import struct
import sys
import time

PACKET = struct.Struct('<6d')
PATTERNS = ('sweep', 'nod', 'roll', 'circle', 'still')


def positive_float(text):
    value = float(text)
    if not math.isfinite(value) or value <= 0:
        raise argparse.ArgumentTypeError('must be a positive number')
    return value


def angle(text):
    value = float(text)
    if not math.isfinite(value) or abs(value) > 180:
        raise argparse.ArgumentTypeError('must be between -180 and 180 degrees')
    return value


def port(text):
    value = int(text)
    if not 1 <= value <= 65535:
        raise argparse.ArgumentTypeError('must be 1-65535')
    return value


def parse_args(argv):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument('--host', default='127.0.0.1', help='where Minecraft listens (default 127.0.0.1)')
    p.add_argument('--port', type=port, default=4242, help='UDP port (default 4242, like opentrack)')
    p.add_argument('--rate', type=positive_float, default=100.0, help='packets per second (goggles: 100)')
    p.add_argument('--pattern', choices=PATTERNS, default='sweep', help='head movement to simulate')
    p.add_argument('--amplitude', type=angle, default=40.0, help='peak angle in degrees for moving patterns')
    p.add_argument('--period', type=positive_float, default=4.0, help='seconds per movement cycle')
    p.add_argument('--duration', type=positive_float, default=None, help='stop after N seconds (default: forever)')
    p.add_argument('--yaw', type=angle, default=0.0, help="'still' pattern: yaw (+ = right)")
    p.add_argument('--pitch', type=angle, default=0.0, help="'still' pattern: pitch (+ = up)")
    p.add_argument('--roll', type=angle, default=0.0, help="'still' pattern: roll (+ = right shoulder)")
    return p.parse_args(argv)


def pose_at(args, t):
    """(yaw, pitch, roll) in degrees at time t, goggles convention."""
    phase = math.sin(2 * math.pi * t / args.period)
    if args.pattern == 'sweep':
        return args.amplitude * phase, 0.0, 0.0
    if args.pattern == 'nod':
        return 0.0, args.amplitude * phase, 0.0
    if args.pattern == 'roll':
        return 0.0, 0.0, args.amplitude * phase
    if args.pattern == 'circle':
        return args.amplitude * phase, args.amplitude / 2 * math.cos(2 * math.pi * t / args.period), 0.0
    return args.yaw, args.pitch, args.roll


def socket_family(host):
    """AF_INET6 for an IPv6 address such as ::1 (the mod can listen there too), else AF_INET as before."""
    try:
        return socket.AF_INET6 if ipaddress.ip_address(host).version == 6 else socket.AF_INET
    except ValueError:  # a host name such as localhost, or '' for any address
        return socket.AF_INET


def main(argv=None):
    args = parse_args(argv)
    try:
        sock = socket.socket(socket_family(args.host), socket.SOCK_DGRAM)
    except OSError as e:
        print(f'Cannot send to {args.host}:{args.port}: {e}', file=sys.stderr)
        return 1
    target = (args.host, args.port)
    interval = 1.0 / args.rate
    start = time.monotonic()
    next_send = start
    sent = 0
    print(f'Sending {args.pattern!r} poses to udp://{args.host}:{args.port} at {args.rate:g} Hz. Ctrl+C to stop.')
    try:
        while args.duration is None or time.monotonic() - start < args.duration:
            yaw, pitch, roll = pose_at(args, time.monotonic() - start)
            sock.sendto(PACKET.pack(0.0, 0.0, 0.0, yaw, pitch, roll), target)
            sent += 1
            if sent % int(max(args.rate, 1)) == 0:
                print(f'\ryaw {yaw:7.2f}  pitch {pitch:7.2f}  roll {roll:7.2f}', end='', flush=True)
            next_send += interval
            time.sleep(max(0.0, next_send - time.monotonic()))
    except KeyboardInterrupt:
        pass
    except OSError as e:
        print(f'\nCannot send to {args.host}:{args.port}: {e}', file=sys.stderr)
        return 1
    finally:
        sock.close()
    print(f'\nSent {sent} packets.')
    return 0


if __name__ == '__main__':
    sys.exit(main())
