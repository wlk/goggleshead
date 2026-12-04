package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AngleMathTest {

	private static final double EPS = 1e-9;

	@Test
	void wrapKeepsValuesInsideHalfOpenRange() {
		assertEquals(0, AngleMath.wrapDegrees(0), EPS);
		assertEquals(179, AngleMath.wrapDegrees(179), EPS);
		assertEquals(-180, AngleMath.wrapDegrees(180), EPS);
		assertEquals(-179, AngleMath.wrapDegrees(181), EPS);
		assertEquals(179, AngleMath.wrapDegrees(-181), EPS);
		assertEquals(10, AngleMath.wrapDegrees(370), EPS);
		assertEquals(-10, AngleMath.wrapDegrees(-730 + 360), EPS);
	}

	@Test
	void shortestDifferenceAcrossTheSeam() {
		assertEquals(2, AngleMath.wrapDegrees(-179 - 179), EPS);
		assertEquals(-2, AngleMath.wrapDegrees(179 - -179), EPS);
	}

	@Test
	void smoothingDisabledSnapsImmediately() {
		assertEquals(1.0, AngleMath.smoothingAlpha(1_000_000, 0), EPS);
		assertEquals(1.0, AngleMath.smoothingAlpha(1_000_000, -5), EPS);
	}

	@Test
	void smoothingAlphaGrowsWithElapsedTime() {
		double shortStep = AngleMath.smoothingAlpha(1_000_000, 20);
		double longStep = AngleMath.smoothingAlpha(16_000_000, 20);

		assertTrue(shortStep > 0 && shortStep < longStep && longStep < 1);
		// One time constant elapsed -> 1 - 1/e of the remaining distance is covered.
		assertEquals(1 - Math.exp(-1), AngleMath.smoothingAlpha(20_000_000, 20), 1e-12);
	}

	@Test
	void smoothingAlphaWithNoElapsedTimeIsZero() {
		assertEquals(0, AngleMath.smoothingAlpha(0, 20), EPS);
		assertEquals(0, AngleMath.smoothingAlpha(-5, 20), EPS);
	}
}
