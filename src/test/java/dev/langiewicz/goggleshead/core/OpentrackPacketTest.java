package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OpentrackPacketTest {

	/**
	 * Bytes produced by the exact call shramko-goggles-link makes in
	 * {@code OpentrackForwarder.send}: {@code struct.pack('<6d', 0, 0, 0, 12.5, -3.25, 1.0)}.
	 */
	private static final byte[] PYTHON_PACKET = HexFormat.of().parseHex(
			"0000000000000000" + "0000000000000000" + "0000000000000000"
					+ "0000000000002940" + "0000000000000ac0" + "000000000000f03f");

	@Test
	void parsesLittleEndianDoublesInOpentrackOrder() {
		Optional<HeadPose> pose = OpentrackPacket.parse(PYTHON_PACKET, 0, PYTHON_PACKET.length);

		assertTrue(pose.isPresent());
		assertEquals(new HeadPose(0, 0, 0, 12.5, -3.25, 1.0), pose.get());
	}

	@Test
	void parsesAtOffsetInsideLargerBuffer() {
		byte[] buffer = new byte[100];
		System.arraycopy(PYTHON_PACKET, 0, buffer, 7, PYTHON_PACKET.length);

		Optional<HeadPose> pose = OpentrackPacket.parse(buffer, 7, PYTHON_PACKET.length);

		assertEquals(12.5, pose.orElseThrow().yaw());
	}

	@Test
	void rejectsWrongLength() {
		assertTrue(OpentrackPacket.parse(PYTHON_PACKET, 0, 47).isEmpty());
		assertTrue(OpentrackPacket.parse(new byte[49], 0, 49).isEmpty());
		assertTrue(OpentrackPacket.parse(new byte[0], 0, 0).isEmpty());
	}

	@Test
	void rejectsRangeOutsideBuffer() {
		assertTrue(OpentrackPacket.parse(PYTHON_PACKET, 10, 48).isEmpty());
		assertTrue(OpentrackPacket.parse(PYTHON_PACKET, -1, 48).isEmpty());
		assertTrue(OpentrackPacket.parse(null, 0, 48).isEmpty());
	}

	@Test
	void rejectsNonFiniteValues() {
		assertTrue(parseOf(new HeadPose(0, 0, 0, Double.NaN, 0, 0)).isEmpty());
		assertTrue(parseOf(new HeadPose(0, Double.POSITIVE_INFINITY, 0, 0, 0, 0)).isEmpty());
	}

	@Test
	void rejectsAnglesOutsideOneTurn() {
		assertTrue(parseOf(new HeadPose(0, 0, 0, 361, 0, 0)).isEmpty());
		assertTrue(parseOf(new HeadPose(0, 0, 0, 0, -400, 0)).isEmpty());
		assertTrue(parseOf(new HeadPose(0, 0, 0, 0, 0, 1e9)).isEmpty());
		assertTrue(parseOf(new HeadPose(0, 0, 0, 360, -360, 180)).isPresent());
	}

	@Test
	void encodeMatchesPythonStructPack() {
		byte[] encoded = OpentrackPacket.encode(new HeadPose(0, 0, 0, 12.5, -3.25, 1.0));

		assertArrayEquals(PYTHON_PACKET, encoded);
	}

	@Test
	void encodeThenParseRoundTrips() {
		HeadPose original = new HeadPose(1.5, -2, 3, 45.25, -10.5, 7.75);

		assertEquals(original, parseOf(original).orElseThrow());
	}

	private static Optional<HeadPose> parseOf(HeadPose pose) {
		byte[] data = OpentrackPacket.encode(pose);
		return OpentrackPacket.parse(data, 0, data.length);
	}
}
