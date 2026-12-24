package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class PoseProcessorTest {

	private static final double EPS = 1e-9;
	private static final long MS = 1_000_000L;
	private static final HeadTrackingConfig NO_SMOOTHING =
			HeadTrackingConfig.defaults().toBuilder().smoothingMs(0).build();
	private static final HeadTrackingConfig ROLL_ON = NO_SMOOTHING.toBuilder()
			.axis(Axis.ROLL, AxisSettings.defaultsFor(Axis.ROLL).withSource(AxisSource.ROLL))
			.build();

	@Test
	void firstPoseBecomesTheCentreWithoutMovingTheView() {
		TrackerState first = step(TrackerState.initial(), pose(40, 10, 5), 10, 10, ROLL_ON);

		assertTrue(first.active());
		assertFalse(first.continuous());
		assertEquals(HeadOffset.ZERO, first.offset());
		assertEquals(HeadOffset.ZERO, PoseProcessor.turnDelta(TrackerState.initial(), first));
	}

	@Test
	void offsetIsMeasuredFromTheCentreInMinecraftsConvention() {
		TrackerState state = step(TrackerState.initial(), pose(100, -20, 10), 0, 0, ROLL_ON);

		state = step(state, pose(110, -5, 25), 10, 10, ROLL_ON);

		assertTrue(state.continuous());
		assertEquals(10, state.offset().yaw(), EPS); // turning right grows yaw in both conventions
		assertEquals(-15, state.offset().pitch(), EPS); // up is goggles pitch > 0 but Minecraft xRot < 0
		assertEquals(15, state.offset().roll(), EPS);
	}

	@Test
	void rollIsOffByDefault() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(0, 0, 12), 10, 10, NO_SMOOTHING);

		assertEquals(0, state.offset().roll(), EPS);
	}

	@Test
	void invertAndScaleApplyPerAxis() {
		HeadTrackingConfig config = NO_SMOOTHING.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withInvert(true).withScale(2))
				.axis(Axis.PITCH, AxisSettings.defaultsFor(Axis.PITCH).withInvert(true).withScale(0.5))
				.axis(Axis.ROLL, ROLL_ON.axis(Axis.ROLL).withInvert(true).withScale(3))
				.build();

		TrackerState state = step(centred(config), pose(10, 10, 10), 10, 10, config);

		assertEquals(-20, state.offset().yaw(), EPS);
		assertEquals(5, state.offset().pitch(), EPS);
		assertEquals(-30, state.offset().roll(), EPS);
	}

	@Test
	void sourcesCanBeSwapped() {
		// Goggles mounted sideways: their pitch should turn the player, their yaw should nod.
		HeadTrackingConfig swapped = NO_SMOOTHING.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withSource(AxisSource.PITCH))
				.axis(Axis.PITCH, AxisSettings.defaultsFor(Axis.PITCH).withSource(AxisSource.YAW))
				.axis(Axis.ROLL, AxisSettings.defaultsFor(Axis.ROLL).withSource(AxisSource.YAW))
				.build();

		TrackerState state = step(centred(swapped), pose(20, 10, 5), 10, 10, swapped);

		assertEquals(10, state.offset().yaw(), EPS);
		assertEquals(-20, state.offset().pitch(), EPS);
		assertEquals(20, state.offset().roll(), EPS);
	}

	@Test
	void limitsClampEachAxisInHeadDirections() {
		HeadTrackingConfig limited = NO_SMOOTHING.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withLimits(-30, 60))
				.axis(Axis.PITCH, AxisSettings.defaultsFor(Axis.PITCH).withLimits(-20, 15))
				.axis(Axis.ROLL, ROLL_ON.axis(Axis.ROLL).withLimits(-5, 10))
				.build();

		TrackerState right = step(centred(limited), pose(90, 40, 30), 10, 10, limited);
		TrackerState left = step(centred(limited), pose(-90, -40, -30), 10, 10, limited);

		assertEquals(60, right.offset().yaw(), EPS);
		assertEquals(-15, right.offset().pitch(), EPS); // 15 up = Minecraft -15
		assertEquals(10, right.offset().roll(), EPS);
		assertEquals(-30, left.offset().yaw(), EPS);
		assertEquals(20, left.offset().pitch(), EPS); // 20 down = Minecraft +20
		assertEquals(-5, left.offset().roll(), EPS);
	}

	@Test
	void limitsApplyAfterScaleAndInvert() {
		HeadTrackingConfig config = NO_SMOOTHING.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withScale(2).withInvert(true).withLimits(-50, 180))
				.build();

		TrackerState state = step(centred(config), pose(40, 0, 0), 10, 10, config);

		assertEquals(-50, state.offset().yaw(), EPS);
	}

	@Test
	void yawStaysContinuousAcrossTheSeam() {
		TrackerState state = step(TrackerState.initial(), pose(170, 0, 0), 0, 0, NO_SMOOTHING);
		state = step(state, pose(-170, 0, 0), 10, 10, NO_SMOOTHING);
		assertEquals(20, state.offset().yaw(), EPS);

		state = step(state, pose(-10, 0, 0), 20, 20, NO_SMOOTHING);
		assertEquals(180, state.offset().yaw(), EPS);

		state = step(state, pose(90, 0, 0), 30, 30, NO_SMOOTHING);
		state = step(state, pose(170, 0, 0), 40, 40, NO_SMOOTHING);
		// A full turn on a swivel chair keeps turning the player instead of snapping back.
		assertEquals(360, state.offset().yaw(), EPS);
	}

	@Test
	void stalePoseDeactivatesTracking() {
		TrackerState state = centred(NO_SMOOTHING);
		long timeout = NO_SMOOTHING.timeoutMs();

		TrackerState fresh = step(state, pose(5, 0, 0), 0, timeout - 1, NO_SMOOTHING);
		TrackerState stale = step(state, pose(5, 0, 0), 0, timeout + 1, NO_SMOOTHING);

		assertTrue(fresh.active());
		assertFalse(stale.active());
		assertEquals(HeadOffset.ZERO, stale.offset());
	}

	@Test
	void smoothingCoversOneMinusOneOverEAfterOneTimeConstant() {
		HeadTrackingConfig smooth = NO_SMOOTHING.toBuilder().smoothingMs(20).build();
		TrackerState state = step(TrackerState.initial(), pose(0, 0, 0), 1000, 1000, smooth);

		state = step(state, pose(30, 0, 0), 1020, 1020, smooth);
		assertEquals(30 * (1 - Math.exp(-1)), state.offset().yaw(), 1e-9);

		// The next frame continues from the smoothed offset, not from the centre.
		state = step(state, pose(30, 0, 0), 1040, 1040, smooth);
		assertEquals(30 * (1 - Math.exp(-2)), state.offset().yaw(), 1e-9);
	}

	@Test
	void noPoseOrDisabledMeansInactive() {
		TrackerState state = centred(NO_SMOOTHING);

		TrackerState noPose = PoseProcessor.step(state, Optional.empty(), 10 * MS, NO_SMOOTHING);
		TrackerState disabled = step(state, pose(5, 0, 0), 10, 10, NO_SMOOTHING.withEnabled(false));

		assertFalse(noPose.active());
		assertFalse(disabled.active());
	}

	@Test
	void reactivationKeepsTheCentreButIsNotContinuousSoThePlayerDoesNotJump() {
		TrackerState centre = step(TrackerState.initial(), pose(100, -20, 10), 0, 0, ROLL_ON);
		TrackerState state = step(centre, pose(110, -20, 10), 10, 10, ROLL_ON);

		TrackerState lost = PoseProcessor.step(state, Optional.empty(), 20 * MS, ROLL_ON);
		TrackerState back = step(lost, pose(130, -25, 17), 30, 30, ROLL_ON);

		assertFalse(lost.continuous());
		assertEquals(HeadOffset.ZERO, lost.offset());
		assertFalse(back.continuous());
		assertEquals(new HeadOffset(30, 5, 7), back.offset());
	}

	@Test
	void onlyAFrameGapLongerThanTheTimeoutBreaksContinuity() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(10, 0, 0), 10, 10, NO_SMOOTHING);
		long atTimeout = 10L + NO_SMOOTHING.timeoutMs();

		TrackerState shortGap = step(state, pose(50, 0, 0), atTimeout, atTimeout, NO_SMOOTHING);
		TrackerState longGap = step(state, pose(50, 0, 0), atTimeout + 1, atTimeout + 1, NO_SMOOTHING);

		assertTrue(shortGap.continuous());
		assertFalse(longGap.continuous());
		assertEquals(HeadOffset.ZERO, PoseProcessor.turnDelta(state, longGap));
	}

	@Test
	void turnDeltaIsDifferenceBetweenContinuousFrames() {
		TrackerState a = step(centred(ROLL_ON), pose(10, -5, 3), 10, 10, ROLL_ON);
		TrackerState b = step(a, pose(14, -7, 4), 20, 20, ROLL_ON);

		assertEquals(new HeadOffset(4, 2, 1), PoseProcessor.turnDelta(a, b));
	}

	private static TrackerState centred(HeadTrackingConfig config) {
		return step(TrackerState.initial(), pose(0, 0, 0), 0, 0, config);
	}

	private static TrackerState step(TrackerState state, HeadPose pose, long receivedMs, long nowMs,
			HeadTrackingConfig config) {
		return PoseProcessor.step(state, Optional.of(new TimedPose(pose, receivedMs * MS)), nowMs * MS, config);
	}

	private static HeadPose pose(double yaw, double pitch, double roll) {
		return new HeadPose(0, 0, 0, yaw, pitch, roll);
	}
}
