package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.HeadOffset;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import dev.langiewicz.goggleshead.core.UdpPoseReceiver;
import eu.midnightdust.lib.config.MidnightConfig;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loader-independent client logic. Loader entrypoints only translate their events into calls to
 * {@link #initialize}, {@link #onClientTick} and {@link #shutdown}; the mixins call
 * {@link #onFrame} and {@link #cameraOffset}.
 */
public final class GogglesHead {

	public static final String MOD_ID = "goggleshead";
	private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	private static volatile HeadTrackingController controller;
	private static volatile KeyBindings keys;
	private static volatile List<String> lastWarnings = List.of();

	private GogglesHead() {
	}

	/** Loads the config and starts the UDP listener. Call once, on the client thread, before any other method. */
	public static void initialize(KeyBindings keyBindings) {
		HeadTrackingConfig config = logged(GogglesHeadConfig.load()).config();
		HeadTrackingController created = new HeadTrackingController(config,
				(address, port) -> UdpPoseReceiver.start(address, port, System::nanoTime), System::nanoTime);
		install(created, keyBindings);
		GogglesHeadConfig.onSave(GogglesHead::applySaved);
		LOG.info("Goggles head tracking ready: mode={}, listening on {}:{}", config.mode(), config.bindAddress(),
				config.port());
	}

	private static void install(HeadTrackingController created, KeyBindings keyBindings) {
		HeadTrackingController previous = controller;
		if (previous != null) {
			previous.stop();
		}
		controller = created;
		keys = keyBindings;
	}

	/** Settings screen, also offered to Mod Menu and NeoForge's mod list. */
	public static Screen settingsScreen(Screen parent) {
		return MidnightConfig.getScreen(parent, MOD_ID);
	}

	/**
	 * Re-reads {@code config/goggleshead.json} and applies it. Must run on the client thread.
	 *
	 * @return the overlay message describing the outcome
	 * @throws IllegalStateException when called from another thread
	 */
	public static Component reloadConfig() {
		requireClientThread();
		HeadTrackingConfig.Validated loaded = logged(GogglesHeadConfig.reload());
		applySaved(loaded);
		String key = loaded.warnings().isEmpty()
				? "goggleshead.message.reloaded"
				: "goggleshead.message.reloaded_with_problems";
		return Component.translatable(key, loaded.warnings().size());
	}

	/** Saves {@code config} (as the settings screen does) and applies it. Must run on the client thread. */
	public static void saveConfig(HeadTrackingConfig config) {
		requireClientThread();
		GogglesHeadConfig.save(config);
	}

	private static void applySaved(HeadTrackingConfig.Validated saved) {
		HeadTrackingController current = controller;
		if (current == null) {
			return;
		}
		logged(saved);
		if (current.applyConfig(saved.config())) {
			LOG.info("Listening for head tracking on {}:{} ({})", saved.config().bindAddress(),
					saved.config().port(), current.receiver().status().detail());
		}
	}

	/** Handles key presses; call at the end of every client tick. */
	public static void onClientTick(Minecraft minecraft) {
		HeadTrackingController current = controller;
		KeyBindings bindings = keys;
		if (current == null || bindings == null) {
			return;
		}
		while (bindings.recentre.consumeClick()) {
			current.recentre();
			showStatus(minecraft, current, Optional.of(Component.translatable("goggleshead.message.recentred")));
		}
		if (pressedOddTimes(bindings.toggle)) {
			saveConfig(current.config().withEnabled(!current.config().enabled()));
			showStatus(minecraft, current, Optional.empty());
		}
		while (bindings.reload.consumeClick()) {
			showStatus(minecraft, current, Optional.of(reloadConfig()));
		}
		while (bindings.settings.consumeClick()) {
			minecraft.gui.setScreen(settingsScreen(minecraft.gui.screen()));
		}
	}

	/** Consumes all queued presses; two presses in one tick cancel out, so the file is written at most once. */
	private static boolean pressedOddTimes(KeyMapping key) {
		boolean odd = false;
		while (key.consumeClick()) {
			odd = !odd;
		}
		return odd;
	}

	/** Stops the UDP listener; call when the client shuts down. */
	public static void shutdown() {
		HeadTrackingController current = controller;
		if (current != null) {
			current.stop();
		}
	}

	/** Per-frame hook called from {@code MouseHandlerMixin}. */
	public static void onFrame(Minecraft minecraft) {
		HeadTrackingController current = controller;
		if (current != null) {
			current.onFrame(minecraft);
		}
	}

	/** Camera offset read by {@code CameraMixin}; zero until the mod is initialised. */
	public static HeadOffset cameraOffset() {
		HeadTrackingController current = controller;
		return current == null ? HeadOffset.ZERO : current.cameraOffset();
	}

	/** True when head tracking is switched on (it may still be waiting for packets). */
	public static boolean isEnabled() {
		HeadTrackingController current = controller;
		return current != null && current.config().enabled();
	}

	/** True when fresh poses are arriving on the configured address and port. */
	public static boolean isReceivingPoses() {
		HeadTrackingController current = controller;
		return current != null && current.status() == TrackingStatus.TRACKING;
	}

	/** Logs validation warnings, but not the same ones again on every save (e.g. each toggle). */
	private static HeadTrackingConfig.Validated logged(HeadTrackingConfig.Validated validated) {
		if (!validated.warnings().equals(lastWarnings)) {
			validated.warnings().forEach(warning -> LOG.warn("{}.json: {}", MOD_ID, warning));
			lastWarnings = validated.warnings();
		}
		return validated;
	}

	private static void requireClientThread() {
		if (!Minecraft.getInstance().isSameThread()) {
			throw new IllegalStateException("must run on the client thread");
		}
	}

	private static void showStatus(Minecraft minecraft, HeadTrackingController current, Optional<Component> prefix) {
		if (minecraft.player == null) {
			return;
		}
		String statusKey = "goggleshead.status." + current.status().name().toLowerCase(Locale.ROOT);
		MutableComponent status = Component.translatable(statusKey, current.receiver().status().detail());
		Component message = prefix.<Component>map(text -> text.copy().append(" ").append(status)).orElse(status);
		minecraft.player.sendOverlayMessage(message);
	}
}
