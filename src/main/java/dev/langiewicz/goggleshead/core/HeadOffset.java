package dev.langiewicz.goggleshead.core;

/**
 * Rotation to add on top of the player's own view, in Minecraft's convention.
 *
 * <p>yaw &gt; 0 turns right (Minecraft {@code yRot} grows), pitch &gt; 0 looks down (Minecraft
 * {@code xRot} grows), roll &gt; 0 tilts the view clockwise as seen by the player.
 */
public record HeadOffset(double yaw, double pitch, double roll) {

	public static final HeadOffset ZERO = new HeadOffset(0, 0, 0);

	/** Normalises {@code -0.0} to {@code 0.0} so that record equality behaves numerically. */
	public HeadOffset {
		yaw += 0.0;
		pitch += 0.0;
		roll += 0.0;
	}

	public boolean isZero() {
		return yaw == 0 && pitch == 0 && roll == 0;
	}

	public HeadOffset minus(HeadOffset other) {
		return new HeadOffset(yaw - other.yaw, pitch - other.pitch, roll - other.roll);
	}

	/** Moves {@code alpha} (0..1) of the way from this offset towards {@code target}. */
	public HeadOffset towards(HeadOffset target, double alpha) {
		return new HeadOffset(
				yaw + (target.yaw - yaw) * alpha,
				pitch + (target.pitch - pitch) * alpha,
				roll + (target.roll - roll) * alpha);
	}
}
