package dev.langiewicz.goggleshead.core;

/**
 * Keeps head pitch and player pitch in step at Minecraft's +-90 degree limit.
 *
 * <p>Head movement past the limit cannot turn the player further. Instead of discarding it (which
 * would leave the view displaced once the head comes back), the overshoot is remembered as
 * {@code excess} and consumed first when the head moves back, so looking straight ahead again
 * returns the player to where they started.
 */
public final class PitchLimiter {

	public static final double MAX_PITCH = 90.0;

	/** Tolerance for "the player is at the limit", absorbing float rounding in Minecraft. */
	private static final double AT_LIMIT_EPSILON = 1e-3;

	/** How far to turn the player now, and how much overshoot is still pending. */
	public record Result(double appliedDelta, double excess) {
	}

	private PitchLimiter() {
	}

	/**
	 * Splits a requested pitch change into the part the player can turn now and the overshoot.
	 *
	 * @param playerPitch the player's current pitch (Minecraft convention, +-90)
	 * @param excess overshoot left over from earlier frames (same sign as the limit it is beyond)
	 * @param requestedDelta pitch change the head asks for this frame
	 */
	public static Result apply(double playerPitch, double excess, double requestedDelta) {
		double pending = isBeyondSameLimit(playerPitch, excess) ? excess : 0;
		double wanted = playerPitch + pending + requestedDelta;
		double reachable = Math.clamp(wanted, -MAX_PITCH, MAX_PITCH);
		return new Result(reachable - playerPitch, wanted - reachable);
	}

	/** Excess only stays meaningful while the player still sits at the limit it overshot. */
	private static boolean isBeyondSameLimit(double playerPitch, double excess) {
		return Math.abs(playerPitch) >= MAX_PITCH - AT_LIMIT_EPSILON && Math.signum(excess) == Math.signum(playerPitch);
	}
}
