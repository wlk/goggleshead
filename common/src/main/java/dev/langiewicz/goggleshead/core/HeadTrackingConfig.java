package dev.langiewicz.goggleshead.core;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Immutable mod configuration. Use {@link #toBuilder()} or {@link #withEnabled(boolean)} to
 * derive changed copies; {@link #validate()} replaces out-of-range values with defaults.
 *
 * @param modEnabled master switch: when false the mod does nothing at all (no listener, no view
 *     changes, keys ignored)
 * @param enabled head tracking on/off while the mod runs (the toggle key); the listener stays open
 */
public record HeadTrackingConfig(
		boolean modEnabled,
		boolean enabled,
		String bindAddress,
		int port,
		TrackingMode mode,
		AxisSettings yawAxis,
		AxisSettings pitchAxis,
		AxisSettings rollAxis,
		double smoothingMs,
		int timeoutMs) {

	/** Loopback only: shramko-goggles-link sends to 127.0.0.1 and nothing on the network should steer the view. */
	@SuppressWarnings("PMD.AvoidUsingHardCodedIP")
	public static final String DEFAULT_BIND_ADDRESS = "127.0.0.1";
	public static final int DEFAULT_PORT = 4242;
	public static final double DEFAULT_SMOOTHING_MS = 10.0;
	public static final int DEFAULT_TIMEOUT_MS = 500;

	public static final int MIN_PORT = 1;
	public static final int MAX_PORT = 65_535;
	public static final double MAX_SMOOTHING_MS = 1_000.0;
	public static final int MIN_TIMEOUT_MS = 50;
	public static final int MAX_TIMEOUT_MS = 60_000;

	/** Result of {@link #validate()}: the sanitised config plus one message per replaced value. */
	public record Validated(HeadTrackingConfig config, List<String> warnings) {

		public Validated {
			warnings = List.copyOf(warnings);
		}
	}

	public static HeadTrackingConfig defaults() {
		return new HeadTrackingConfig(true, true, DEFAULT_BIND_ADDRESS, DEFAULT_PORT, TrackingMode.PLAYER,
				AxisSettings.defaultsFor(Axis.YAW), AxisSettings.defaultsFor(Axis.PITCH),
				AxisSettings.defaultsFor(Axis.ROLL), DEFAULT_SMOOTHING_MS, DEFAULT_TIMEOUT_MS);
	}

	public AxisSettings axis(Axis axis) {
		return switch (axis) {
			case YAW -> yawAxis;
			case PITCH -> pitchAxis;
			case ROLL -> rollAxis;
		};
	}

	public HeadTrackingConfig withEnabled(boolean value) {
		return toBuilder().enabled(value).build();
	}

	public HeadTrackingConfig withModEnabled(boolean value) {
		return toBuilder().modEnabled(value).build();
	}

	/** True when both configs listen on the same address and port (no socket restart needed). */
	public boolean sameListener(HeadTrackingConfig other) {
		return port == other.port && Objects.equals(bindAddress, other.bindAddress);
	}

	/** True when the configs differ at most in {@link #enabled()}, the switch the toggle key flips. */
	public boolean sameExceptEnabled(HeadTrackingConfig other) {
		return withEnabled(other.enabled).equals(other);
	}

	/** {@link #timeoutMs()} in nanoseconds, the unit of the monotonic clock poses are stamped with. */
	public long timeoutNanos() {
		return TimeUnit.MILLISECONDS.toNanos(timeoutMs);
	}

	public Builder toBuilder() {
		return new Builder(this);
	}

	public Validated validate() {
		HeadTrackingConfig fallback = defaults();
		List<String> warnings = new ArrayList<>();
		Builder fixed = toBuilder();
		checkBindAddress(fixed, warnings);
		if (port < MIN_PORT || port > MAX_PORT) {
			warnings.add("port " + port + " is not in " + MIN_PORT + "-" + MAX_PORT + "; using " + fallback.port);
			fixed.port(fallback.port);
		}
		if (mode == null) {
			warnings.add("mode is missing; using " + fallback.mode);
			fixed.mode(fallback.mode);
		}
		for (Axis axis : Axis.values()) {
			fixed.axis(axis, checkAxis(axis, axis(axis), warnings));
		}
		if (!(smoothingMs >= 0 && smoothingMs <= MAX_SMOOTHING_MS)) {
			warnings.add("smoothingMs " + smoothingMs + " is not in 0-" + MAX_SMOOTHING_MS + "; using "
					+ fallback.smoothingMs);
			fixed.smoothingMs(fallback.smoothingMs);
		}
		if (timeoutMs < MIN_TIMEOUT_MS || timeoutMs > MAX_TIMEOUT_MS) {
			warnings.add("timeoutMs " + timeoutMs + " is not in " + MIN_TIMEOUT_MS + "-" + MAX_TIMEOUT_MS
					+ "; using " + fallback.timeoutMs);
			fixed.timeoutMs(fallback.timeoutMs);
		}
		return new Validated(fixed.build(), warnings);
	}

	private static AxisSettings checkAxis(Axis axis, AxisSettings settings, List<String> warnings) {
		if (settings == null) {
			warnings.add(axis.label() + " settings are missing; using defaults");
			return AxisSettings.defaultsFor(axis);
		}
		AxisSettings.Validated result = settings.validate(axis);
		warnings.addAll(result.warnings());
		return result.settings();
	}

	private void checkBindAddress(Builder fixed, List<String> warnings) {
		Optional<InetAddress> address = IpLiteral.parse(bindAddress);
		if (address.isEmpty()) {
			warnings.add("bindAddress '" + bindAddress + "' is not an IP address; using " + DEFAULT_BIND_ADDRESS);
			fixed.bindAddress(DEFAULT_BIND_ADDRESS);
		} else if (!address.get().isLoopbackAddress()) {
			warnings.add("bindAddress " + bindAddress + " listens on the network: any device that can reach this "
					+ "computer can move your view. Use " + DEFAULT_BIND_ADDRESS
					+ " unless the tracker runs on another computer.");
		}
	}

	/** Builder used to derive modified copies; never mutates an existing config. */
	public static final class Builder {
		private boolean modEnabled;
		private boolean enabled;
		private String bindAddress;
		private int port;
		private TrackingMode mode;
		private AxisSettings yawAxis;
		private AxisSettings pitchAxis;
		private AxisSettings rollAxis;
		private double smoothingMs;
		private int timeoutMs;

		private Builder(HeadTrackingConfig source) {
			modEnabled = source.modEnabled;
			enabled = source.enabled;
			bindAddress = source.bindAddress;
			port = source.port;
			mode = source.mode;
			yawAxis = source.yawAxis;
			pitchAxis = source.pitchAxis;
			rollAxis = source.rollAxis;
			smoothingMs = source.smoothingMs;
			timeoutMs = source.timeoutMs;
		}

		public Builder modEnabled(boolean value) {
			modEnabled = value;
			return this;
		}

		public Builder enabled(boolean value) {
			enabled = value;
			return this;
		}

		public Builder bindAddress(String value) {
			bindAddress = value;
			return this;
		}

		public Builder port(int value) {
			port = value;
			return this;
		}

		public Builder mode(TrackingMode value) {
			mode = value;
			return this;
		}

		public Builder axis(Axis axis, AxisSettings value) {
			yawAxis = axis == Axis.YAW ? value : yawAxis;
			pitchAxis = axis == Axis.PITCH ? value : pitchAxis;
			rollAxis = axis == Axis.ROLL ? value : rollAxis;
			return this;
		}

		public Builder smoothingMs(double value) {
			smoothingMs = value;
			return this;
		}

		public Builder timeoutMs(int value) {
			timeoutMs = value;
			return this;
		}

		public HeadTrackingConfig build() {
			return new HeadTrackingConfig(modEnabled, enabled, bindAddress, port, mode, yawAxis, pitchAxis, rollAxis,
					smoothingMs, timeoutMs);
		}
	}
}
