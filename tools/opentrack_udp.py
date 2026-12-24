"""What the UDP tools share: the opentrack packet format and argument helpers."""
import argparse
import ipaddress
import socket
import struct

PACKET = struct.Struct('<6d')  # x, y, z, yaw, pitch, roll
DEFAULT_HOST = '127.0.0.1'
DEFAULT_PORT = 4242


def port(text):
    value = int(text)
    if not 1 <= value <= 65535:
        raise argparse.ArgumentTypeError('must be 1-65535')
    return value


def socket_family(host):
    """AF_INET6 for an IPv6 address such as ::1 (the mod can listen there too), else AF_INET."""
    try:
        return socket.AF_INET6 if ipaddress.ip_address(host).version == 6 else socket.AF_INET
    except ValueError:  # a host name such as localhost, or '' for any address
        return socket.AF_INET
