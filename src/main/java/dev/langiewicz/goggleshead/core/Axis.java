package dev.langiewicz.goggleshead.core;

import java.util.Locale;

/** A rotation axis of the Minecraft view, with the largest offset the game can use on it. */
public enum Axis {
	YAW(180),
	PITCH(90),
	ROLL(180);

	private final double limit;

	Axis(double limit) {
		this.limit = limit;
	}

	/** Largest absolute offset in degrees; limits of {@code [-limit, limit]} mean "unlimited". */
	public double limit() {
		return limit;
	}

	/** Lower-case name used in config keys and messages. */
	public String label() {
		return name().toLowerCase(Locale.ROOT);
	}
}
