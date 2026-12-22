package dev.langiewicz.goggleshead.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/**
 * opentrack "UDP over network" wire format, as sent by shramko-goggles-link.
 *
 * <p>Exactly 48 bytes: six little-endian IEEE-754 doubles in the order x, y, z, yaw, pitch, roll
 * (Python: {@code struct.pack('<6d', x, y, z, yaw, pitch, roll)}).
 */
public final class OpentrackPacket {

	public static final int SIZE = 6 * Double.BYTES;

	/** Anything beyond one full turn cannot come from a real head; treat it as corrupt. */
	static final double MAX_ABS_ANGLE = 360.0;

	private OpentrackPacket() {
	}

	/** Parses one datagram; returns empty for anything that is not a sane opentrack pose. */
	public static Optional<HeadPose> parse(byte[] data, int offset, int length) {
		if (data == null || length != SIZE || offset < 0 || offset > data.length - SIZE) {
			return Optional.empty();
		}
		ByteBuffer buffer = ByteBuffer.wrap(data, offset, SIZE).order(ByteOrder.LITTLE_ENDIAN);
		HeadPose pose = new HeadPose(
				buffer.getDouble(), buffer.getDouble(), buffer.getDouble(),
				buffer.getDouble(), buffer.getDouble(), buffer.getDouble());
		return isSane(pose) ? Optional.of(pose) : Optional.empty();
	}

	/** Encodes a pose exactly like {@code OpentrackForwarder.send} in shramko-goggles-link. */
	public static byte[] encode(HeadPose pose) {
		return ByteBuffer.allocate(SIZE)
				.order(ByteOrder.LITTLE_ENDIAN)
				.putDouble(pose.x())
				.putDouble(pose.y())
				.putDouble(pose.z())
				.putDouble(pose.yaw())
				.putDouble(pose.pitch())
				.putDouble(pose.roll())
				.array();
	}

	private static boolean isSane(HeadPose pose) {
		return Double.isFinite(pose.x())
				&& Double.isFinite(pose.y())
				&& Double.isFinite(pose.z())
				&& isAngle(pose.yaw())
				&& isAngle(pose.pitch())
				&& isAngle(pose.roll());
	}

	/** False for NaN and the infinities too: no comparison with them holds. */
	private static boolean isAngle(double degrees) {
		return Math.abs(degrees) <= MAX_ABS_ANGLE;
	}
}
