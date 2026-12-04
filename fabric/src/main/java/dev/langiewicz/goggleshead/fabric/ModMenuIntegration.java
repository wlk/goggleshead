package dev.langiewicz.goggleshead.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.langiewicz.goggleshead.client.GogglesHead;

/** Adds the settings screen to Mod Menu's "Configure" button (only loaded when Mod Menu is installed). */
public final class ModMenuIntegration implements ModMenuApi {

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return GogglesHead::settingsScreen;
	}
}
