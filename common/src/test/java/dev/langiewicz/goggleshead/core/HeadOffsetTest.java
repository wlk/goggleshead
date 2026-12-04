package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeadOffsetTest {

	@Test
	void negativeZeroEqualsZero() {
		assertEquals(HeadOffset.ZERO, new HeadOffset(-0.0, -0.0, -0.0));
	}

	@Test
	void isZeroOnlyWhenEveryAxisIsZero() {
		assertTrue(HeadOffset.ZERO.isZero());
		assertFalse(new HeadOffset(1, 0, 0).isZero());
		assertFalse(new HeadOffset(0, 1, 0).isZero());
		assertFalse(new HeadOffset(0, 0, 1).isZero());
	}

	@Test
	void minusSubtractsPerAxis() {
		HeadOffset result = new HeadOffset(5, 7, 9).minus(new HeadOffset(1, 2, 3));

		assertEquals(new HeadOffset(4, 5, 6), result);
	}

	@Test
	void towardsInterpolatesPerAxis() {
		HeadOffset from = new HeadOffset(10, 20, 30);
		HeadOffset to = new HeadOffset(20, 0, 40);

		assertEquals(from, from.towards(to, 0));
		assertEquals(to, from.towards(to, 1));
		assertEquals(new HeadOffset(12.5, 15, 32.5), from.towards(to, 0.25));
	}
}
