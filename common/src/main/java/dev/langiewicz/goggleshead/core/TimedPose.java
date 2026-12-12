package dev.langiewicz.goggleshead.core;

import java.util.Objects;

/** A pose together with the monotonic time ({@link System#nanoTime()} scale) it arrived at. */
public record TimedPose(HeadPose pose, long receivedAtNanos) {

	public TimedPose {
		Objects.requireNonNull(pose, "pose");
	}

	/** True while the pose is at most {@code maxAgeNanos} old at {@code nowNanos} (same clock). */
	public boolean isFreshAt(long nowNanos, long maxAgeNanos) {
		return nowNanos - receivedAtNanos <= maxAgeNanos;
	}
}
