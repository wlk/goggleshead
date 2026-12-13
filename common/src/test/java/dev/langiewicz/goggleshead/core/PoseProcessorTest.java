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
	void initialStateIsInactiveWithZeroOffset() {
		TrackerState state = TrackerState.initial();

		assertFalse(state.active());
		assertEquals(HeadOffset.ZERO, state.offset());
	}

	@Test
	void firstPoseBecomesTheCentre() {
		TrackerState state = step(TrackerState.initial(), pose(30, 10, 5), 0, 0, NO_SMOOTHING);

		assertTrue(state.active());
		assertEquals(HeadOffset.ZERO, state.offset());
	}

	@Test
	void turningHeadRightTurnsPlayerRight() {
		TrackerState state = centred(NO_SMOOTHING);

		state = step(state, pose(20, 0, 0), 10, 10, NO_SMOOTHING);

		// Minecraft yaw grows when turning right, like goggles yaw.
		assertEquals(20, state.offset().yaw(), EPS);
	}

	@Test
	void lookingUpGivesNegativeMinecraftPitch() {
		TrackerState state = centred(NO_SMOOTHING);

		state = step(state, pose(0, 15, 0), 10, 10, NO_SMOOTHING);

		// Goggles pitch > 0 is "up"; Minecraft xRot < 0 is "up".
		assertEquals(-15, state.offset().pitch(), EPS);
	}

	@Test
	void rollIsOffByDefault() {
		TrackerState off = step(centred(NO_SMOOTHING), pose(0, 0, 12), 10, 10, NO_SMOOTHING);
		TrackerState on = step(centred(ROLL_ON), pose(0, 0, 12), 10, 10, ROLL_ON);

		assertEquals(0, off.offset().roll(), EPS);
		assertEquals(12, on.offset().roll(), EPS);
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
	void noneSourceDisablesAnAxis() {
		HeadTrackingConfig noYaw = NO_SMOOTHING.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withSource(AxisSource.NONE))
				.build();

		TrackerState state = step(centred(noYaw), pose(45, 10, 0), 10, 10, noYaw);

		assertEquals(0, state.offset().yaw(), EPS);
		assertEquals(-10, state.offset().pitch(), EPS);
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
	void pitchDrivenByUnwrappedYawStaysWithinMinecraftRange() {
		HeadTrackingConfig config = NO_SMOOTHING.toBuilder()
				.axis(Axis.PITCH, AxisSettings.defaultsFor(Axis.PITCH).withSource(AxisSource.YAW).withScale(3))
				.build();

		TrackerState state = step(centred(config), pose(60, 0, 0), 10, 10, config);

		assertEquals(-90, state.offset().pitch(), EPS);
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
	void offsetIsRelativeToCentre() {
		TrackerState state = step(TrackerState.initial(), pose(100, -20, 0), 0, 0, NO_SMOOTHING);

		state = step(state, pose(110, -25, 0), 10, 10, NO_SMOOTHING);

		assertEquals(10, state.offset().yaw(), EPS);
		assertEquals(5, state.offset().pitch(), EPS);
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
	void poseExactlyAtTimeoutIsStillFresh() {
		long timeout = NO_SMOOTHING.timeoutMs();

		TrackerState state = step(centred(NO_SMOOTHING), pose(5, 0, 0), 100, 100 + timeout, NO_SMOOTHING);

		assertTrue(state.active());
	}

	@Test
	void rollIsRelativeToCentreRoll() {
		TrackerState state = step(TrackerState.initial(), pose(0, 0, 10), 0, 0, ROLL_ON);

		state = step(state, pose(0, 0, 25), 10, 10, ROLL_ON);

		assertEquals(15, state.offset().roll(), EPS);
	}

	@Test
	void smoothingCoversOneMinusOneOverEAfterOneTimeConstant() {
		HeadTrackingConfig smooth = NO_SMOOTHING.toBuilder().smoothingMs(20).build();
		TrackerState state = step(TrackerState.initial(), pose(0, 0, 0), 1000, 1000, smooth);

		state = step(state, pose(30, 0, 0), 1020, 1020, smooth);

		assertEquals(30 * (1 - Math.exp(-1)), state.offset().yaw(), 1e-9);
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
	void recentreMakesCurrentHeadDirectionForward() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(40, 10, 0), 10, 10, NO_SMOOTHING);

		state = PoseProcessor.recentre(state);
		state = step(state, pose(40, 10, 0), 20, 20, NO_SMOOTHING);
		assertEquals(HeadOffset.ZERO, state.offset());
		assertFalse(state.continuous());

		state = step(state, pose(45, 10, 0), 30, 30, NO_SMOOTHING);
		assertEquals(5, state.offset().yaw(), EPS);
		assertTrue(state.continuous());
	}

	@Test
	void smoothingApproachesTargetGradually() {
		HeadTrackingConfig smooth = NO_SMOOTHING.toBuilder().smoothingMs(20).build();
		TrackerState state = centred(smooth);

		TrackerState first = step(state, pose(30, 0, 0), 0, 1, smooth);
		TrackerState later = first;
		for (long frame = 1; frame < 100; frame++) {
			long nowMs = frame * 10;
			later = step(later, pose(30, 0, 0), nowMs, nowMs, smooth);
		}

		assertTrue(first.offset().yaw() > 0 && first.offset().yaw() < 30);
		assertEquals(30, later.offset().yaw(), 1e-3);
	}

	@Test
	void reactivationIsNotContinuousSoPlayerDoesNotJump() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(10, 0, 0), 10, 10, NO_SMOOTHING);
		assertTrue(state.continuous());

		TrackerState lost = PoseProcessor.step(state, Optional.empty(), 20 * MS, NO_SMOOTHING);
		TrackerState back = step(lost, pose(30, 0, 0), 30, 30, NO_SMOOTHING);

		assertFalse(lost.continuous());
		assertFalse(back.continuous());
		assertEquals(30, back.offset().yaw(), EPS);
	}

	@Test
	void longGapBetweenFramesBreaksContinuity() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(10, 0, 0), 10, 10, NO_SMOOTHING);
		long gapMs = NO_SMOOTHING.timeoutMs() + 1L;

		TrackerState afterGap = step(state, pose(50, 0, 0), 10 + gapMs, 10 + gapMs, NO_SMOOTHING);
		TrackerState shortGap = step(state, pose(50, 0, 0), 10 + gapMs - 2, 10 + gapMs - 2, NO_SMOOTHING);

		assertFalse(afterGap.continuous());
		assertTrue(shortGap.continuous());
		assertEquals(HeadOffset.ZERO, PoseProcessor.turnDelta(state, afterGap));
	}

	@Test
	void frameGapExactlyAtTheTimeoutKeepsContinuity() {
		TrackerState state = step(centred(NO_SMOOTHING), pose(10, 0, 0), 10, 10, NO_SMOOTHING);
		long gapMs = NO_SMOOTHING.timeoutMs();

		TrackerState next = step(state, pose(50, 0, 0), 10 + gapMs, 10 + gapMs, NO_SMOOTHING);

		assertTrue(next.continuous());
	}

	@Test
	void turnDeltaIsDifferenceBetweenContinuousFrames() {
		TrackerState a = step(centred(NO_SMOOTHING), pose(10, -5, 0), 10, 10, NO_SMOOTHING);
		TrackerState b = step(a, pose(14, -7, 0), 20, 20, NO_SMOOTHING);

		HeadOffset delta = PoseProcessor.turnDelta(a, b);

		assertEquals(4, delta.yaw(), EPS);
		assertEquals(2, delta.pitch(), EPS);
	}

	@Test
	void turnDeltaIsZeroWhenNotContinuous() {
		TrackerState a = centred(NO_SMOOTHING);
		TrackerState b = PoseProcessor.recentre(step(a, pose(14, -7, 0), 20, 20, NO_SMOOTHING));
		TrackerState c = step(b, pose(50, 0, 0), 30, 30, NO_SMOOTHING);

		assertEquals(HeadOffset.ZERO, PoseProcessor.turnDelta(b, c));
		assertEquals(HeadOffset.ZERO, PoseProcessor.turnDelta(TrackerState.initial(), a));
	}

	@Test
	void stepNeverMutatesThePreviousState() {
		TrackerState before = centred(NO_SMOOTHING);
		TrackerState snapshot = before;

		step(before, pose(90, 20, 0), 10, 10, NO_SMOOTHING);

		assertEquals(snapshot, before);
		assertEquals(HeadOffset.ZERO, before.offset());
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
