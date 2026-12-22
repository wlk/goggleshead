package dev.langiewicz.goggleshead.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * The mod's key mappings. The loader entrypoint registers {@link #all()} with its loader's API; all
 * keys can be rebound in Options → Controls → Key Binds → Goggles Head Tracking. The client tick
 * reads presses through the {@code consume} methods, never through the mappings themselves.
 */
public final class KeyBindings {

	public static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath(GogglesHead.MOD_ID, "main");

	private final KeyMapping recentre;
	private final KeyMapping toggle;
	private final KeyMapping reload;
	private final KeyMapping settings;

	private KeyBindings(KeyMapping recentre, KeyMapping toggle, KeyMapping reload, KeyMapping settings) {
		this.recentre = recentre;
		this.toggle = toggle;
		this.reload = reload;
		this.settings = settings;
	}

	/** Creates (but does not register) the mappings in {@code category}. */
	public static KeyBindings create(KeyMapping.Category category) {
		return new KeyBindings(
				new KeyMapping("key.goggleshead.recentre", InputConstants.KEY_R, category),
				new KeyMapping("key.goggleshead.toggle", InputConstants.KEY_H, category),
				new KeyMapping("key.goggleshead.reload", InputConstants.UNKNOWN.getValue(), category),
				new KeyMapping("key.goggleshead.settings", InputConstants.UNKNOWN.getValue(), category));
	}

	public List<KeyMapping> all() {
		return List.of(recentre, toggle, reload, settings);
	}

	/** Consumes one queued press of the recentre key; false once none is left. */
	boolean consumeRecentre() {
		return recentre.consumeClick();
	}

	/**
	 * Consumes every queued press of the tracking toggle key and returns whether tracking should
	 * flip: two presses in one tick cancel out, so the config file is written at most once.
	 */
	boolean consumeToggle() {
		return drain(toggle) % 2 != 0;
	}

	/** Consumes one queued press of the reload key; false once none is left. */
	boolean consumeReload() {
		return reload.consumeClick();
	}

	/** Consumes one queued press of the settings key; false once none is left. */
	boolean consumeSettings() {
		return settings.consumeClick();
	}

	/** Drops every queued recentre and toggle press, so they do not fire later; returns how many there were. */
	int discardTrackingPresses() {
		return drain(recentre) + drain(toggle);
	}

	/** Consumes every queued press of {@code key} and returns how many there were. */
	private static int drain(KeyMapping key) {
		int presses = 0;
		while (key.consumeClick()) {
			presses++;
		}
		return presses;
	}
}
