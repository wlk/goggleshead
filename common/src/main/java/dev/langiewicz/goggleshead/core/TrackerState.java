package dev.langiewicz.goggleshead.core;

import java.util.Objects;

/**
 * Immutable snapshot of the head-tracking pipeline, advanced once per rendered frame by
 * {@link PoseProcessor#step}.
 *
 * @param active whether a fresh pose drove this frame
 * @param continuous whether {@link #offset} continues the previous frame's offset, so the
 *     difference between the two is real head movement (false after recentre or reactivation)
 * @param offset smoothed rotation to add to the view, Minecraft convention
 * @param centred whether a reference ("straight ahead") pose has been captured
 * @param centrePitch goggles pitch of the reference pose
 * @param centreRoll goggles roll of the reference pose
 * @param lastYaw last goggles yaw seen, used to unwrap yaw across the +-180 seam
 * @param relativeYaw unwrapped yaw relative to the reference pose; may exceed +-180
 * @param lastFrameNanos time of the previous step, for frame-rate independent smoothing
 */
public record TrackerState(
		boolean active,
		boolean continuous,
		HeadOffset offset,
		boolean centred,
		double centrePitch,
		double centreRoll,
		double lastYaw,
		double relativeYaw,
		long lastFrameNanos) {

	public TrackerState {
		Objects.requireNonNull(offset, "offset");
	}

	public static TrackerState initial() {
		return new TrackerState(false, false, HeadOffset.ZERO, false, 0, 0, 0, 0, 0);
	}

	/** The first fresh pose becomes "straight ahead": active, but no offset yet. */
	static TrackerState centredOn(HeadPose pose, long nowNanos) {
		return new TrackerState(true, false, HeadOffset.ZERO, true, pose.pitch(), pose.roll(), pose.yaw(), 0, nowNanos);
	}

	/** A frame driven by {@code pose}, measured from this state's centre. */
	TrackerState tracked(HeadPose pose, double unwrappedYaw, HeadOffset newOffset, boolean continues, long nowNanos) {
		return new TrackerState(true, continues, newOffset, true, centrePitch, centreRoll, pose.yaw(), unwrappedYaw,
				nowNanos);
	}

	/** A frame without a fresh pose: no offset, but the centre is kept for when poses return. */
	TrackerState inactiveAt(long nowNanos) {
		return new TrackerState(false, false, HeadOffset.ZERO, centred, centrePitch, centreRoll, lastYaw, relativeYaw,
				nowNanos);
	}

	/** Forgets the centre, so the next fresh pose becomes "straight ahead"; keeps the frame time. */
	TrackerState recentred() {
		return new TrackerState(false, false, HeadOffset.ZERO, false, 0, 0, 0, 0, lastFrameNanos);
	}
}
