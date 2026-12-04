package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PitchLimiterTest {

	private static final double EPS = 1e-9;

	@Test
	void deltaInsideLimitsIsAppliedFully() {
		PitchLimiter.Result result = PitchLimiter.apply(10, 0, 5);

		assertEquals(5, result.appliedDelta(), EPS);
		assertEquals(0, result.excess(), EPS);
	}

	@Test
	void movementPastTheLimitIsRememberedAsExcess() {
		PitchLimiter.Result result = PitchLimiter.apply(85, 0, 20);

		assertEquals(5, result.appliedDelta(), EPS);
		assertEquals(15, result.excess(), EPS);
	}

	@Test
	void comingBackConsumesTheExcessBeforeMovingThePlayer() {
		PitchLimiter.Result partial = PitchLimiter.apply(90, 15, -10);
		assertEquals(0, partial.appliedDelta(), EPS);
		assertEquals(5, partial.excess(), EPS);

		PitchLimiter.Result rest = PitchLimiter.apply(90, 5, -15);
		assertEquals(-10, rest.appliedDelta(), EPS);
		assertEquals(0, rest.excess(), EPS);
	}

	@Test
	void headReturningToCentreReturnsPlayerToStart() {
		double pitch = 80;
		double excess = 0;
		for (double delta : new double[] {30, 20, -25, -25}) {
			PitchLimiter.Result step = PitchLimiter.apply(pitch, excess, delta);
			pitch += step.appliedDelta();
			excess = step.excess();
		}

		assertEquals(80, pitch, EPS);
		assertEquals(0, excess, EPS);
	}

	@Test
	void excessIsDroppedOnceSomethingElseMovedThePlayerOffTheLimit() {
		// The mouse pulled the view down from 90 to 50 while 15 degrees of head excess were pending.
		PitchLimiter.Result result = PitchLimiter.apply(50, 15, -10);

		assertEquals(-10, result.appliedDelta(), EPS);
		assertEquals(0, result.excess(), EPS);
	}

	@Test
	void upperLimitWorksTheSameWay() {
		PitchLimiter.Result result = PitchLimiter.apply(-88, 0, -10);

		assertEquals(-2, result.appliedDelta(), EPS);
		assertEquals(-8, result.excess(), EPS);
	}

	@Test
	void exactlyAtTheLimitHasNoExcess() {
		PitchLimiter.Result result = PitchLimiter.apply(80, 0, 10);

		assertEquals(10, result.appliedDelta(), EPS);
		assertEquals(0, result.excess(), EPS);
	}
}
