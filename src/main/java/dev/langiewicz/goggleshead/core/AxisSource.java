package dev.langiewicz.goggleshead.core;

/** Which goggles axis drives a Minecraft axis; {@link #NONE} turns the Minecraft axis off. */
public enum AxisSource {
	YAW,
	PITCH,
	ROLL,
	NONE;

	/** Picks this source's angle from the head rotation relative to the centre (head convention). */
	public double select(HeadOffset head) {
		return switch (this) {
			case YAW -> head.yaw();
			case PITCH -> head.pitch();
			case ROLL -> head.roll();
			case NONE -> 0;
		};
	}
}
