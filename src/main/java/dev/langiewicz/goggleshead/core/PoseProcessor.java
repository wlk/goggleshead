package dev.langiewicz.goggleshead.core;

import java.util.Optional;

/**
 * Pure functions turning raw goggles poses into per-frame Minecraft view offsets.
 *
 * <p>The first pose (and the pose after {@link #recentre}) defines "straight ahead"; offsets are
 * measured from it, like the head-tracked pan in shramko-goggles-link's {@code PanController}.
 */
public final class PoseProcessor {

	private static final long NANOS_PER_MILLI = 1_000_000L;

	private PoseProcessor() {
	}

	/** Advances the pipeline by one frame. Never modifies {@code previous}. */
	public static TrackerState step(TrackerState previous, Optional<TimedPose> latest, long nowNanos,
			HeadTrackingConfig config) {
		Optional<HeadPose> fresh = latest
				.filter(timed -> config.enabled())
				.filter(timed -> nowNanos - timed.receivedAtNanos() <= config.timeoutMs() * NANOS_PER_MILLI)
				.map(TimedPose::pose);
		if (fresh.isEmpty()) {
			return inactive(previous, nowNanos);
		}
		HeadPose pose = fresh.get();
		if (!previous.centred()) {
			return new TrackerState(true, false, HeadOffset.ZERO, true, pose.pitch(), pose.roll(), pose.yaw(), 0,
					nowNanos);
		}
		double relativeYaw = previous.relativeYaw() + AngleMath.wrapDegrees(pose.yaw() - previous.lastYaw());
		HeadOffset head = new HeadOffset(relativeYaw, pose.pitch() - previous.centrePitch(),
				AngleMath.wrapDegrees(pose.roll() - previous.centreRoll()));
		HeadOffset target = toMinecraft(head, config);
		// A frame gap longer than the timeout (game frozen, window dragged) is treated like lost tracking.
		boolean continuous = previous.active()
				&& nowNanos - previous.lastFrameNanos() <= config.timeoutMs() * NANOS_PER_MILLI;
		HeadOffset offset = continuous
				? previous.offset().towards(target,
						AngleMath.smoothingAlpha(nowNanos - previous.lastFrameNanos(), config.smoothingMs()))
				: target;
		return new TrackerState(true, continuous, offset, true, previous.centrePitch(), previous.centreRoll(),
				pose.yaw(), relativeYaw, nowNanos);
	}

	/** Forgets the reference pose; the next fresh pose becomes "straight ahead". */
	public static TrackerState recentre(TrackerState state) {
		return new TrackerState(false, false, HeadOffset.ZERO, false, 0, 0, 0, 0, state.lastFrameNanos());
	}

	/**
	 * Rotation the player should turn by this frame in {@link TrackingMode#PLAYER} mode: the change
	 * of offset between two continuous frames, or zero when the frames are not continuous (so
	 * recentring, losing and regaining tracking never yank the player's view).
	 */
	public static HeadOffset turnDelta(TrackerState previous, TrackerState current) {
		if (!current.continuous() || !current.active() || !previous.active()) {
			return HeadOffset.ZERO;
		}
		return current.offset().minus(previous.offset());
	}

	private static TrackerState inactive(TrackerState previous, long nowNanos) {
		return new TrackerState(false, false, HeadOffset.ZERO, previous.centred(), previous.centrePitch(),
				previous.centreRoll(), previous.lastYaw(), previous.relativeYaw(), nowNanos);
	}

	/**
	 * Maps head angles relative to the centre (yaw/roll &gt; 0 = right, pitch &gt; 0 = up) to
	 * Minecraft offsets: per-axis source, invert, scale and limits, then Minecraft's pitch sign.
	 */
	private static HeadOffset toMinecraft(HeadOffset head, HeadTrackingConfig config) {
		double yaw = config.axis(Axis.YAW).map(Axis.YAW, head);
		// Head pitch > 0 looks up, Minecraft xRot > 0 looks down.
		double pitch = -config.axis(Axis.PITCH).map(Axis.PITCH, head);
		double roll = config.axis(Axis.ROLL).map(Axis.ROLL, head);
		return new HeadOffset(yaw, pitch, roll);
	}
}
