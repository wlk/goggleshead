package dev.langiewicz.goggleshead.fabric;

import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.client.KeyBindings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** Fabric entrypoint: forwards Fabric API events to {@link GogglesHead}. */
public final class GogglesHeadFabric implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		KeyBindings keys = KeyBindings.create(KeyMapping.Category.register(KeyBindings.CATEGORY_ID));
		keys.all().forEach(KeyMappingHelper::registerKeyMapping);
		GogglesHead.initialize(keys);
		ClientTickEvents.END_CLIENT_TICK.register(GogglesHead::onClientTick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> GogglesHead.shutdown());
	}
}
