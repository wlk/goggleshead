package dev.langiewicz.goggleshead.core;

/** Small angle helpers shared by the pose pipeline. */
public final class AngleMath {

	private static final double FULL_TURN = 360.0;
	private static final double HALF_TURN = 180.0;
	private static final double NANOS_PER_MILLI = 1_000_000.0;

	private AngleMath() {
	}

	/** Wraps any angle into {@code [-180, 180)} degrees. */
	public static double wrapDegrees(double degrees) {
		double wrapped = (degrees + HALF_TURN) % FULL_TURN;
		if (wrapped < 0) {
			wrapped += FULL_TURN;
		}
		return wrapped - HALF_TURN;
	}

	/**
	 * Frame-rate independent exponential smoothing factor.
	 *
	 * @param elapsedNanos time since the previous frame
	 * @param timeConstantMs smoothing time constant; {@code <= 0} disables smoothing
	 * @return fraction (0..1) of the remaining distance to cover this frame
	 */
	public static double smoothingAlpha(long elapsedNanos, double timeConstantMs) {
		if (timeConstantMs <= 0) {
			return 1.0;
		}
		if (elapsedNanos <= 0) {
			return 0.0;
		}
		double elapsedMs = elapsedNanos / NANOS_PER_MILLI;
		return 1.0 - Math.exp(-elapsedMs / timeConstantMs);
	}
}
