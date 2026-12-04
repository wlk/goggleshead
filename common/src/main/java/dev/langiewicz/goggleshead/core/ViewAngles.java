package dev.langiewicz.goggleshead.core;

/**
 * Camera angles in Minecraft's convention (degrees; pitch &gt; 0 looks down). Both loaders compute
 * the first-person camera with {@link #plus}: Fabric in a camera mixin, NeoForge in its camera
 * angles event.
 */
public record ViewAngles(float yaw, float pitch, float roll) {

	public static final float MAX_PITCH = 90.0F;

	/** Adds a head offset; pitch stays within Minecraft's +-90 degrees. */
	public ViewAngles plus(HeadOffset offset) {
		if (offset.isZero()) {
			return this;
		}
		return new ViewAngles(yaw + (float) offset.yaw(),
				Math.clamp(pitch + (float) offset.pitch(), -MAX_PITCH, MAX_PITCH),
				roll + (float) offset.roll());
	}

	/** True when both look in the same direction (equal yaw and pitch), whatever the roll. */
	public boolean sameDirection(ViewAngles other) {
		return Float.compare(yaw, other.yaw) == 0 && Float.compare(pitch, other.pitch) == 0;
	}
}
