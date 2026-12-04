package dev.langiewicz.goggleshead.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * The mod's key mappings. The loader entrypoint registers {@link #all()} with its loader's API; all
 * keys can be rebound in Options → Controls → Key Binds → Goggles Head Tracking.
 */
public final class KeyBindings {

	public static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath(GogglesHead.MOD_ID, "main");

	final KeyMapping recentre;
	final KeyMapping toggle;
	final KeyMapping reload;
	final KeyMapping settings;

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
}
