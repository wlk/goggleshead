package dev.langiewicz.goggleshead.neoforge;

import com.google.common.base.Suppliers;
import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.client.KeyBindings;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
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
		modBus.addListener(this::clientSetup);
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(mod, parent) -> GogglesHead.settingsScreen(parent));
		NeoForge.EVENT_BUS.addListener(
				(ClientTickEvent.Post event) -> GogglesHead.onClientTick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> GogglesHead.shutdown());
		// Low priority: add the head on top of whatever other mods did to the camera.
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CameraAngles::addHeadOffset);
	}

	private void registerKeys(RegisterKeyMappingsEvent event) {
		event.registerCategory(category);
		keys.get().all().forEach(event::register);
	}

	@SuppressWarnings("FutureReturnValueIgnored") // NeoForge reports failed enqueued work as a loading error
	private void clientSetup(FMLClientSetupEvent event) {
		// Setup events run on worker threads; initialise on the client thread like Fabric does.
		event.enqueueWork(() -> GogglesHead.initialize(keys.get()));
	}
}
