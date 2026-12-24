package dev.langiewicz.goggleshead.core;

import java.util.Optional;

/**
 * Pure functions turning raw goggles poses into per-frame Minecraft view offsets.
 *
 * <p>The first pose after {@link TrackerState#initial()} defines "straight ahead"; offsets are
 * measured from it, like the head-tracked pan in shramko-goggles-link's {@code PanController}.
 */
public final class PoseProcessor {

	private PoseProcessor() {
	}

	/** Advances the pipeline by one frame. Never modifies {@code previous}. */
	public static TrackerState step(TrackerState previous, Optional<TimedPose> latest, long nowNanos,
			HeadTrackingConfig config) {
		long timeoutNanos = config.timeoutNanos();
		Optional<HeadPose> fresh = latest
				.filter(timed -> config.enabled() && timed.isFreshAt(nowNanos, timeoutNanos))
				.map(TimedPose::pose);
		if (fresh.isEmpty()) {
			return previous.inactiveAt(nowNanos);
		}
		HeadPose pose = fresh.get();
		if (!previous.centred()) {
			return TrackerState.centredOn(pose, nowNanos);
		}
		double relativeYaw = previous.relativeYaw() + AngleMath.wrapDegrees(pose.yaw() - previous.lastYaw());
		HeadOffset head = new HeadOffset(relativeYaw, pose.pitch() - previous.centrePitch(),
				AngleMath.wrapDegrees(pose.roll() - previous.centreRoll()));
		HeadOffset target = toMinecraft(head, config);
		long elapsedNanos = nowNanos - previous.lastFrameNanos();
		// A frame gap longer than the timeout (game frozen, window dragged) is treated like lost tracking.
		boolean continuous = previous.active() && elapsedNanos <= timeoutNanos;
		HeadOffset offset = continuous
				? previous.offset().towards(target, AngleMath.smoothingAlpha(elapsedNanos, config.smoothingMs()))
				: target;
		return previous.tracked(pose, relativeYaw, offset, continuous, nowNanos);
	}

	/**
	 * Rotation the player should turn by this frame in {@link TrackingMode#PLAYER} mode: the change
	 * of offset between two continuous frames, or zero when the frames are not continuous (so
	 * recentring, losing and regaining tracking never yank the player's view).
	 */
	public static HeadOffset turnDelta(TrackerState previous, TrackerState current) {
		return current.continuous() ? current.offset().minus(previous.offset()) : HeadOffset.ZERO;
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
