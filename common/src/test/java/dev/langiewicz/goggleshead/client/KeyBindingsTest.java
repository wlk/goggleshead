package dev.langiewicz.goggleshead.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KeyBindingsTest {

	private KeyBindings keys;

	@BeforeEach
	void createKeys() {
		keys = KeyBindings.create(new KeyMapping.Category(KeyBindings.CATEGORY_ID));
		// Mappings are global in Minecraft: drop presses left over from an earlier test's instance.
		keys.discardTrackingPresses();
	}

	@Test
	void everyMappingIsOffered() {
		assertEquals(4, keys.all().size());
	}

	@Test
	void recentrePressesAreConsumedOneAtATime() {
		press(InputConstants.KEY_R, 2);

		assertTrue(keys.consumeRecentre());
		assertTrue(keys.consumeRecentre());
		assertFalse(keys.consumeRecentre());
	}

	@Test
	void togglePressesInOneTickCancelOutInPairs() {
		assertFalse(keys.consumeToggle());

		press(InputConstants.KEY_H, 1);
		assertTrue(keys.consumeToggle());

		press(InputConstants.KEY_H, 2);
		assertFalse(keys.consumeToggle());

		press(InputConstants.KEY_H, 3);
		assertTrue(keys.consumeToggle());
		assertFalse(keys.consumeToggle());
	}

	@Test
	void discardingDropsRecentreAndTogglePressesAndCountsThem() {
		press(InputConstants.KEY_R, 2);
		press(InputConstants.KEY_H, 1);

		assertEquals(3, keys.discardTrackingPresses());
		assertFalse(keys.consumeRecentre());
		assertFalse(keys.consumeToggle());
		assertEquals(0, keys.discardTrackingPresses());
	}

	@Test
	void unboundReloadAndSettingsKeysHaveNoPresses() {
		assertFalse(keys.consumeReload());
		assertFalse(keys.consumeSettings());
	}

	private static void press(int keyCode, int times) {
		for (int i = 0; i < times; i++) {
			KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(keyCode));
		}
	}
}
