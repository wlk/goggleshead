package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.Axis;
import dev.langiewicz.goggleshead.core.AxisSettings;
import dev.langiewicz.goggleshead.core.AxisSource;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.TrackingMode;
import eu.midnightdust.lib.config.MidnightConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MidnightLib view of the config: MidnightLib stores {@code config/goggleshead.json} and builds the
 * settings screen from these public static fields. The rest of the mod never reads the fields; it
 * gets a validated, immutable {@link HeadTrackingConfig} from {@link #load()}, {@link #reload()}
 * or the save listener. Invalid values are replaced with defaults and written back.
 */
@SuppressWarnings({"PMD.MutableStaticState", "PMD.FieldNamingConventions"}) // MidnightLib's field model
public final class GogglesHeadConfig extends MidnightConfig {

	/** Annotation values must be constants; these mirror {@link Axis#limit()} (checked by a test). */
	static final double YAW_LIMIT = 180;
	static final double PITCH_LIMIT = 90;
	static final double ROLL_LIMIT = 180;
	/** Mirrors {@code AxisSettings.MAX_SCALE} (checked by a test). */
	static final double MAX_SCALE = 10;
	private static final String GENERAL = "general";
	private static final String YAW = "yaw";
	private static final String PITCH = "pitch";
	private static final String ROLL = "roll";
	private static final int SCALE_PRECISION = 100;
	private static final int WHOLE_NUMBERS = 1;
	private static final String BACKUP_SUFFIX = ".bak";
	private static final Logger LOG = LoggerFactory.getLogger(GogglesHead.MOD_ID);
	private static final HeadTrackingConfig DEFAULTS = HeadTrackingConfig.defaults();

	@Entry(category = GENERAL)
	public static boolean modEnabled = DEFAULTS.modEnabled();
	@Entry(category = GENERAL)
	public static boolean enabled = DEFAULTS.enabled();
	@Entry(category = GENERAL)
	public static TrackingMode mode = DEFAULTS.mode();
	@Entry(category = GENERAL)
	public static String bindAddress = DEFAULTS.bindAddress();
	@Entry(category = GENERAL, min = HeadTrackingConfig.MIN_PORT, max = HeadTrackingConfig.MAX_PORT)
	public static int port = DEFAULTS.port();
	@Entry(category = GENERAL, min = 0, max = HeadTrackingConfig.MAX_SMOOTHING_MS, isSlider = true,
			precision = WHOLE_NUMBERS)
	public static double smoothingMs = DEFAULTS.smoothingMs();
	@Entry(category = GENERAL, min = HeadTrackingConfig.MIN_TIMEOUT_MS, max = HeadTrackingConfig.MAX_TIMEOUT_MS)
	public static int timeoutMs = DEFAULTS.timeoutMs();

	@Entry(category = YAW)
	public static AxisSource yawSource = DEFAULTS.yawAxis().source();
	@Entry(category = YAW)
	public static boolean yawInvert = DEFAULTS.yawAxis().invert();
	@Entry(category = YAW, min = 0, max = MAX_SCALE, isSlider = true, precision = SCALE_PRECISION)
	public static double yawScale = DEFAULTS.yawAxis().scale();
	@Entry(category = YAW, min = -YAW_LIMIT, max = 0, isSlider = true, precision = WHOLE_NUMBERS)
	public static double yawMin = DEFAULTS.yawAxis().min();
	@Entry(category = YAW, min = 0, max = YAW_LIMIT, isSlider = true, precision = WHOLE_NUMBERS)
	public static double yawMax = DEFAULTS.yawAxis().max();

	@Entry(category = PITCH)
	public static AxisSource pitchSource = DEFAULTS.pitchAxis().source();
	@Entry(category = PITCH)
	public static boolean pitchInvert = DEFAULTS.pitchAxis().invert();
	@Entry(category = PITCH, min = 0, max = MAX_SCALE, isSlider = true, precision = SCALE_PRECISION)
	public static double pitchScale = DEFAULTS.pitchAxis().scale();
	@Entry(category = PITCH, min = -PITCH_LIMIT, max = 0, isSlider = true, precision = WHOLE_NUMBERS)
	public static double pitchMin = DEFAULTS.pitchAxis().min();
	@Entry(category = PITCH, min = 0, max = PITCH_LIMIT, isSlider = true, precision = WHOLE_NUMBERS)
	public static double pitchMax = DEFAULTS.pitchAxis().max();

	@Entry(category = ROLL)
	public static AxisSource rollSource = DEFAULTS.rollAxis().source();
	@Entry(category = ROLL)
	public static boolean rollInvert = DEFAULTS.rollAxis().invert();
	@Entry(category = ROLL, min = 0, max = MAX_SCALE, isSlider = true, precision = SCALE_PRECISION)
	public static double rollScale = DEFAULTS.rollAxis().scale();
	@Entry(category = ROLL, min = -ROLL_LIMIT, max = 0, isSlider = true, precision = WHOLE_NUMBERS)
	public static double rollMin = DEFAULTS.rollAxis().min();
	@Entry(category = ROLL, min = 0, max = ROLL_LIMIT, isSlider = true, precision = WHOLE_NUMBERS)
	public static double rollMax = DEFAULTS.rollAxis().max();

	private static volatile GogglesHeadConfig instance;
	private static volatile Consumer<HeadTrackingConfig.Validated> saveListener = validated -> { };
	/** Set while MidnightLib reads the file: its "write on read failure" must not overwrite the file. */
	private static volatile boolean reading;

	/** Set by MidnightLib (through {@link #writeChanges}) when it could not read the file. */
	private volatile boolean readFailed;

	/** Registers the config with MidnightLib and reads the file (creating it with defaults if missing). */
	public static HeadTrackingConfig.Validated load() {
		return read(() -> instance = register(GogglesHead.MOD_ID, GogglesHeadConfig.class));
	}

	/** Re-reads the file, e.g. after it was edited by hand. */
	public static HeadTrackingConfig.Validated reload() {
		GogglesHeadConfig loaded = requireLoaded();
		return read(loaded::loadValuesFromJson);
	}

	/** Replaces the stored config, writes the file and notifies the save listener. */
	public static void save(HeadTrackingConfig config) {
		store(config);
		requireLoaded().writeChanges();
	}

	/** Called with the validated config every time it is saved (settings screen "Done", {@link #save}). */
	public static void onSave(Consumer<HeadTrackingConfig.Validated> listener) {
		saveListener = listener;
	}

	/**
	 * MidnightLib's save hook (settings screen "Done", {@link #save}): validate, write the sanitised
	 * values, then apply them. While the file is being read, MidnightLib calls this to replace a file
	 * it could not read; that is only recorded here and handled by {@link #read}.
	 */
	@Override
	public void writeChanges() {
		if (reading) {
			readFailed = true;
			return;
		}
		HeadTrackingConfig.Validated validated = snapshot().validate();
		store(validated.config());
		super.writeChanges();
		notifySaved(validated);
	}

	private static void notifySaved(HeadTrackingConfig.Validated validated) {
		try {
			saveListener.accept(validated);
		} catch (RuntimeException e) {
			LOG.error("Could not apply the saved head tracking settings", e);
		}
	}

	/**
	 * Runs a MidnightLib read, then validates the fields. A missing file is created with defaults;
	 * an unreadable file is backed up before it is rewritten, and reported as a warning.
	 */
	private static HeadTrackingConfig.Validated read(Runnable midnightLibRead) {
		GogglesHeadConfig previous = instance;
		if (previous != null) {
			previous.readFailed = false;
		}
		reading = true;
		try {
			midnightLibRead.run();
		} finally {
			reading = false;
		}
		GogglesHeadConfig loaded = requireLoaded();
		boolean failed = loaded.readFailed;
		Path file = loaded.getJsonFilePath();
		List<String> problems = new ArrayList<>();
		if (failed && Files.exists(file)) {
			problems.add(backUp(file));
		}
		HeadTrackingConfig current = snapshot();
		HeadTrackingConfig.Validated validated = current.validate();
		if (failed || !validated.config().equals(current)) {
			store(validated.config());
			loaded.writeWithoutNotifying();
		}
		problems.addAll(validated.warnings());
		return new HeadTrackingConfig.Validated(validated.config(), problems);
	}

	private static String backUp(Path file) {
		Path backup = file.resolveSibling(file.getFileName() + BACKUP_SUFFIX);
		try {
			Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			return "the file could not be read (saved a copy as " + backup.getFileName()
					+ "); unreadable values keep their previous or default values";
		} catch (IOException e) {
			LOG.error("Could not back up unreadable {}", file, e);
			return "the file could not be read and could not be backed up (" + e.getMessage()
					+ "); unreadable values keep their previous or default values";
		}
	}

	private void writeWithoutNotifying() {
		super.writeChanges();
	}

	private static GogglesHeadConfig requireLoaded() {
		GogglesHeadConfig current = instance;
		if (current == null) {
			throw new IllegalStateException("GogglesHeadConfig.load() has not been called");
		}
		return current;
	}

	/** Current field values as an (unvalidated) immutable config. */
	static HeadTrackingConfig snapshot() {
		return DEFAULTS.toBuilder()
				.modEnabled(modEnabled)
				.enabled(enabled)
				.mode(mode)
				.bindAddress(bindAddress)
				.port(port)
				.smoothingMs(smoothingMs)
				.timeoutMs(timeoutMs)
				.axis(Axis.YAW, new AxisSettings(yawSource, yawScale, yawInvert, yawMin, yawMax))
				.axis(Axis.PITCH, new AxisSettings(pitchSource, pitchScale, pitchInvert, pitchMin, pitchMax))
				.axis(Axis.ROLL, new AxisSettings(rollSource, rollScale, rollInvert, rollMin, rollMax))
				.build();
	}

	/** Replaces all field values; {@code config} must be validated. */
	static void store(HeadTrackingConfig config) {
		modEnabled = config.modEnabled();
		enabled = config.enabled();
		mode = config.mode();
		bindAddress = config.bindAddress();
		port = config.port();
		smoothingMs = config.smoothingMs();
		timeoutMs = config.timeoutMs();
		storeYaw(config.yawAxis());
		storePitch(config.pitchAxis());
		storeRoll(config.rollAxis());
	}

	private static void storeYaw(AxisSettings axis) {
		yawSource = axis.source();
		yawScale = axis.scale();
		yawInvert = axis.invert();
		yawMin = axis.min();
		yawMax = axis.max();
	}

	private static void storePitch(AxisSettings axis) {
		pitchSource = axis.source();
		pitchScale = axis.scale();
		pitchInvert = axis.invert();
		pitchMin = axis.min();
		pitchMax = axis.max();
	}

	private static void storeRoll(AxisSettings axis) {
		rollSource = axis.source();
		rollScale = axis.scale();
		rollInvert = axis.invert();
		rollMin = axis.min();
		rollMax = axis.max();
	}
}
