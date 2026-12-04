package dev.langiewicz.goggleshead.core;

import java.util.ArrayList;
import java.util.List;

/**
 * How one Minecraft axis follows the head: which goggles axis drives it, how strongly, in which
 * direction, and how far it may go. Limits are in the head's convention (yaw/roll &gt; 0 = right,
 * pitch &gt; 0 = up), measured after scale and invert.
 */
public record AxisSettings(AxisSource source, double scale, boolean invert, double min, double max) {

	public static final double DEFAULT_SCALE = 1.0;
	public static final double MAX_SCALE = 10.0;
	static final double MIN_SCALE = 0.0;

	/** Result of {@link #validate(Axis)}: the sanitised settings plus one message per replaced value. */
	public record Validated(AxisSettings settings, List<String> warnings) {

		public Validated {
			warnings = List.copyOf(warnings);
		}
	}

	/** Yaw and pitch follow the head one to one; roll is off because a tilting view is disorienting. */
	public static AxisSettings defaultsFor(Axis axis) {
		AxisSource source = switch (axis) {
			case YAW -> AxisSource.YAW;
			case PITCH -> AxisSource.PITCH;
			case ROLL -> AxisSource.NONE;
		};
		return new AxisSettings(source, DEFAULT_SCALE, false, -axis.limit(), axis.limit());
	}

	public AxisSettings withSource(AxisSource value) {
		return new AxisSettings(value, scale, invert, min, max);
	}

	public AxisSettings withScale(double value) {
		return new AxisSettings(source, value, invert, min, max);
	}

	public AxisSettings withInvert(boolean value) {
		return new AxisSettings(source, scale, value, min, max);
	}

	public AxisSettings withLimits(double newMin, double newMax) {
		return new AxisSettings(source, scale, invert, newMin, newMax);
	}

	/** Replaces each invalid value with the axis default and explains why. */
	public Validated validate(Axis axis) {
		AxisSettings defaults = defaultsFor(axis);
		List<String> warnings = new ArrayList<>();
		AxisSource fixedSource = source == null ? defaults.source : source;
		if (source == null) {
			warnings.add(axis.label() + " source is missing; using " + defaults.source);
		}
		boolean scaleValid = scale >= MIN_SCALE && scale <= MAX_SCALE;
		if (!scaleValid) {
			warnings.add(axis.label() + " scale " + scale + " is not in " + MIN_SCALE + "-" + MAX_SCALE
					+ " (use invert to flip the axis); using " + DEFAULT_SCALE);
		}
		boolean limitsValid = min >= -axis.limit() && max <= axis.limit() && min <= 0 && max >= 0;
		if (!limitsValid) {
			warnings.add(axis.label() + " limits " + min + ".." + max + " must lie within -" + axis.limit() + ".."
					+ axis.limit() + " and include 0; using " + defaults.min + ".." + defaults.max);
		}
		AxisSettings fixed = new AxisSettings(fixedSource, scaleValid ? scale : DEFAULT_SCALE, invert,
				limitsValid ? min : defaults.min, limitsValid ? max : defaults.max);
		return new Validated(fixed, warnings);
	}

	/**
	 * True for a yaw axis whose limits cover the whole circle: yaw is then never clamped, so full
	 * turns on a swivel chair keep turning the player. Pitch and roll are always clamped.
	 */
	public boolean isUnlimited(Axis axis) {
		return axis == Axis.YAW && min <= -axis.limit() && max >= axis.limit();
	}

	/** Clamps a head-convention angle to the limits, unless the axis is unlimited. */
	public double clamp(Axis axis, double value) {
		return isUnlimited(axis) ? value : Math.clamp(value, min, max);
	}

	/** Angle for {@code axis} in head convention: source angle, inverted and scaled, then limited. */
	public double map(Axis axis, HeadOffset head) {
		double sign = invert ? -1 : 1;
		return clamp(axis, sign * scale * source.select(head));
	}
}
