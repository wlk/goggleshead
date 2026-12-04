package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.ReceiverStatus;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import dev.langiewicz.goggleshead.core.UdpPoseReceiver;
import dev.langiewicz.goggleshead.core.ViewAngles;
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
 * {@link #onFrame} and {@link #cameraView}.
 */
public final class GogglesHead {

	public static final String MOD_ID = "goggleshead";
	private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	private static volatile HeadTrackingController controller;
	private static volatile KeyBindings keys;
	private static volatile List<String> lastWarnings = List.of();

	private GogglesHead() {
	}

	/**
	 * Loads the config and starts the UDP listener. Call once, on the client thread; until then the
	 * other methods leave the game alone.
	 */
	public static void initialize(KeyBindings keyBindings) {
		HeadTrackingConfig config = logged(GogglesHeadConfig.load()).config();
		HeadTrackingController created = new HeadTrackingController(config,
				(address, port) -> UdpPoseReceiver.start(address, port, System::nanoTime), System::nanoTime);
		install(created, keyBindings);
		GogglesHeadConfig.onSave(GogglesHead::applySaved);
		logListener(created, "Goggles head tracking ready");
	}

	private static void logListener(HeadTrackingController current, String event) {
		HeadTrackingConfig config = current.config();
		current.receiver().ifPresentOrElse(
				receiver -> logReceiver(event, config, receiver.status()),
				() -> LOG.info("{}: the mod is switched off in its settings, nothing is changed in the game", event));
	}

	private static void logReceiver(String event, HeadTrackingConfig config, ReceiverStatus status) {
		if (status.state() == ReceiverStatus.State.LISTENING) {
			LOG.info("{}: mode={}, listening on {}:{} ({})", event, config.mode(),
					config.bindAddress(), config.port(), status.detail());
		} else {
			LOG.warn("{}: mode={}, NOT listening on {}:{} ({})", event, config.mode(),
					config.bindAddress(), config.port(), status.detail());
		}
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
			logListener(current, "Goggles head tracking settings applied");
		}
	}

	/** Handles key presses; call at the end of every client tick. */
	public static void onClientTick(Minecraft minecraft) {
		HeadTrackingController current = controller;
		KeyBindings bindings = keys;
		if (current == null || bindings == null) {
			return;
		}
		if (current.isActive()) {
			handleTrackingKeys(minecraft, current, bindings);
		} else {
			ignoreTrackingKeys(minecraft, current, bindings);
		}
		while (bindings.reload.consumeClick()) {
			showStatus(minecraft, current, Optional.of(reloadConfig()));
		}
		while (bindings.settings.consumeClick()) {
			minecraft.gui.setScreen(settingsScreen(minecraft.gui.screen()));
		}
	}

	private static void handleTrackingKeys(Minecraft minecraft, HeadTrackingController current,
			KeyBindings bindings) {
		while (bindings.recentre.consumeClick()) {
			current.recentre();
			showStatus(minecraft, current, Optional.of(Component.translatable("goggleshead.message.recentred")));
		}
		if (pressedOddTimes(bindings.toggle)) {
			saveConfig(current.config().withEnabled(!current.config().enabled()));
			showStatus(minecraft, current, Optional.empty());
		}
	}

	/**
	 * The mod is switched off: the recentre and toggle keys (R, H) must not change anything. Their
	 * presses are dropped so they do not fire later, and the player is told why nothing happened.
	 * The optional reload and settings keys still work, so the mod can be switched back on.
	 */
	private static void ignoreTrackingKeys(Minecraft minecraft, HeadTrackingController current,
			KeyBindings bindings) {
		int dropped = discardClicks(bindings.recentre) + discardClicks(bindings.toggle);
		if (dropped > 0) {
			showStatus(minecraft, current, Optional.empty());
		}
	}

	/** Consumes all queued presses and returns how many there were. */
	private static int discardClicks(KeyMapping key) {
		int presses = 0;
		while (key.consumeClick()) {
			presses++;
		}
		if (presses > 0) {
			LOG.debug("{} ignored: the mod is switched off", key.getName());
		}
		return presses;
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

	/**
	 * The first-person camera rotation with the head offset added; loaders call this from their
	 * camera hook. Returns {@code entity} itself while there is no offset (or before initialisation).
	 */
	public static ViewAngles cameraView(ViewAngles entity) {
		HeadTrackingController current = controller;
		return current == null ? entity : entity.plus(current.cameraOffset());
	}

	/** True when the mod and head tracking are switched on (it may still be waiting for packets). */
	public static boolean isEnabled() {
		HeadTrackingController current = controller;
		return current != null && current.isActive() && current.config().enabled();
	}

	/** The config in use; empty before initialisation. */
	public static Optional<HeadTrackingConfig> currentConfig() {
		HeadTrackingController current = controller;
		return current == null ? Optional.empty() : Optional.of(current.config());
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

	/** Translation key of the overlay message for {@code status}. */
	static String statusKey(TrackingStatus status) {
		return MOD_ID + ".status." + status.name().toLowerCase(Locale.ROOT);
	}

	private static void showStatus(Minecraft minecraft, HeadTrackingController current, Optional<Component> prefix) {
		if (minecraft.player == null) {
			return;
		}
		String statusKey = statusKey(current.status());
		String listener = current.receiver().map(receiver -> receiver.status().detail()).orElse("");
		MutableComponent status = Component.translatable(statusKey, listener);
		Component message = prefix.<Component>map(text -> text.copy().append(" ").append(status)).orElse(status);
		minecraft.player.sendOverlayMessage(message);
	}
}
