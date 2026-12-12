#!/usr/bin/env python3
"""Show the head poses shramko-goggles-link publishes, to check rate and axis signs.

Listens where Minecraft would (127.0.0.1:4242), so close Minecraft (or change the port) first.
Turn your head right: yaw should grow. Look up: pitch should grow. Tilt right: roll should grow.
If an axis moves the other way, turn on its "Invert" setting (yawInvert / pitchInvert / rollInvert in
config/goggleshead.json).
"""
import argparse
import ipaddress
import socket
import struct
import sys
import time

PACKET = struct.Struct('<6d')


def port(text):
    value = int(text)
    if not 1 <= value <= 65535:
        raise argparse.ArgumentTypeError('must be 1-65535')
    return value


def socket_family(host):
    """AF_INET6 for an IPv6 address such as ::1 (the mod can listen there too), else AF_INET as before."""
    try:
        return socket.AF_INET6 if ipaddress.ip_address(host).version == 6 else socket.AF_INET
    except ValueError:  # a host name such as localhost, or '' for any address
        return socket.AF_INET


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument('--host', default='127.0.0.1', help='address to listen on (default 127.0.0.1)')
    p.add_argument('--port', type=port, default=4242, help='UDP port (default 4242)')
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
