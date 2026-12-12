package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TimedPoseTest {

	private static final HeadPose STRAIGHT = new HeadPose(0, 0, 0, 0, 0, 0);
	private static final long RECEIVED = 1_000;
	private static final long MAX_AGE = 500;

	@Test
	void poseIsFreshUpToAndIncludingItsMaximumAge() {
		TimedPose timed = new TimedPose(STRAIGHT, RECEIVED);

		assertTrue(timed.isFreshAt(RECEIVED, MAX_AGE));
		assertTrue(timed.isFreshAt(RECEIVED + MAX_AGE, MAX_AGE));
		assertFalse(timed.isFreshAt(RECEIVED + MAX_AGE + 1, MAX_AGE));
	}

	@Test
	void poseIsRequired() {
		assertThrows(NullPointerException.class, () -> new TimedPose(null, RECEIVED));
	}
}
