package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ViewAnglesTest {

	private static final float EPS = 1e-5F;

	@Test
	void addsEveryAxisOfTheOffset() {
		ViewAngles view = new ViewAngles(10, 20, 5).plus(new HeadOffset(30, -15, 12));

		assertEquals(40, view.yaw(), EPS);
		assertEquals(5, view.pitch(), EPS);
		assertEquals(17, view.roll(), EPS);
	}

	@Test
	void pitchStaysWithinMinecraftLimits() {
		assertEquals(90, new ViewAngles(0, 80, 0).plus(new HeadOffset(0, 30, 0)).pitch(), EPS);
		assertEquals(-90, new ViewAngles(0, -80, 0).plus(new HeadOffset(0, -30, 0)).pitch(), EPS);
		assertEquals(90, new ViewAngles(0, 90, 0).plus(new HeadOffset(0, 0, 0)).pitch(), EPS);
	}

	@Test
	void zeroOffsetKeepsTheSameAngles() {
		ViewAngles view = new ViewAngles(1, 2, 3);

		assertSame(view, view.plus(HeadOffset.ZERO));
	}

	@Test
	void sameDirectionComparesYawAndPitchButNotRoll() {
		ViewAngles view = new ViewAngles(1, 2, 3);

		assertTrue(view.sameDirection(view.plus(new HeadOffset(0, 0, 10))));
		assertFalse(view.sameDirection(new ViewAngles(1.5F, 2, 3)));
		assertFalse(view.sameDirection(new ViewAngles(1, 2.5F, 3)));
	}
}
