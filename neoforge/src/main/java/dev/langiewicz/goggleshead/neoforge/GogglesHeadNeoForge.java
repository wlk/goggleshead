package dev.langiewicz.goggleshead.neoforge;

import com.google.common.base.Suppliers;
import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.client.KeyBindings;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** NeoForge entrypoint: forwards NeoForge events to {@link GogglesHead}. */
@Mod(value = GogglesHead.MOD_ID, dist = Dist.CLIENT)
public final class GogglesHeadNeoForge {

	private final KeyMapping.Category category = new KeyMapping.Category(KeyBindings.CATEGORY_ID);
	/** Created on the client thread by the first event that needs them; mod constructors run in parallel. */
	private final Supplier<KeyBindings> keys = Suppliers.memoize(() -> KeyBindings.create(category));

	public GogglesHeadNeoForge(IEventBus modBus, ModContainer container) {
		modBus.addListener(this::registerKeys);
		modBus.addListener((FMLClientSetupEvent event) -> initializeOnClientThread());
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(mod, parent) -> GogglesHead.settingsScreen(parent));
		NeoForge.EVENT_BUS.addListener(
				(ClientTickEvent.Post event) -> GogglesHead.onClientTick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> GogglesHead.shutdown());
		// The camera offset is added by CameraMixin, not by ViewportEvent.ComputeCameraAngles (see there).
	}

	private void registerKeys(RegisterKeyMappingsEvent event) {
		event.registerCategory(category);
		keys.get().all().forEach(event::register);
	}

	/**
	 * Setup events and their {@code enqueueWork} run on mod-loading threads, not on the client
	 * thread. The start-up is handed to the client thread, as on Fabric; it runs as soon as the game
	 * loop starts.
	 */
	private void initializeOnClientThread() {
		Minecraft.getInstance().execute(() -> GogglesHead.initialize(keys.get()));
	}
}
