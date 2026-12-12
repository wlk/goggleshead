package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TrackerStateTest {

	private static final HeadPose POSE = new HeadPose(0, 0, 0, 30, 10, 5);
	private static final long NOW = 1_000;
	private static final long LATER = 2_000;

	@Test
	void firstPoseBecomesTheCentreWithoutAnOffset() {
		TrackerState state = TrackerState.centredOn(POSE, NOW);

		assertEquals(new TrackerState(true, false, HeadOffset.ZERO, true, 10, 5, 30, 0, NOW), state);
	}

	@Test
	void trackedFrameKeepsTheCentreAndRecordsTheNewPose() {
		HeadOffset offset = new HeadOffset(4, -2, 1);
		HeadPose turned = new HeadPose(0, 0, 0, 40, 12, 6);

		TrackerState state = TrackerState.centredOn(POSE, NOW).tracked(turned, 10, offset, true, LATER);

		assertEquals(new TrackerState(true, true, offset, true, 10, 5, 40, 10, LATER), state);
	}

	@Test
	void inactiveFrameDropsTheOffsetButKeepsTheCentre() {
		TrackerState tracked = TrackerState.centredOn(POSE, NOW)
				.tracked(POSE, 360, new HeadOffset(4, -2, 1), true, NOW);

		TrackerState state = tracked.inactiveAt(LATER);

		assertEquals(new TrackerState(false, false, HeadOffset.ZERO, true, 10, 5, 30, 360, LATER), state);
	}

	@Test
	void recentredForgetsTheCentreButKeepsTheFrameTime() {
		TrackerState tracked = TrackerState.centredOn(POSE, NOW)
				.tracked(POSE, 360, new HeadOffset(4, -2, 1), true, LATER);

		TrackerState state = tracked.recentred();

		assertFalse(state.centred());
		assertFalse(state.active());
		assertEquals(new TrackerState(false, false, HeadOffset.ZERO, false, 0, 0, 0, 0, LATER), state);
	}

	@Test
	void initialStateHasNoCentre() {
		TrackerState state = TrackerState.initial();

		assertFalse(state.centred());
		assertTrue(state.offset().isZero());
	}
}
