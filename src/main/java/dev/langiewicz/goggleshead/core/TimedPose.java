package dev.langiewicz.goggleshead.core;

import java.util.Objects;

/** A pose together with the monotonic time ({@link System#nanoTime()} scale) it arrived at. */
public record TimedPose(HeadPose pose, long receivedAtNanos) {

	public TimedPose {
		Objects.requireNonNull(pose, "pose");
	}
}
