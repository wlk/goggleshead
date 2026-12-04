package dev.langiewicz.goggleshead.e2e.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import dev.langiewicz.goggleshead.e2e.GameDriver;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link GameDriver} for NeoForge, which has no client game test API: the test thread synchronises
 * with client ticks and runs actions through {@link Minecraft#submit}.
 */
final class NeoForgeGameDriver implements GameDriver {

	private static final Logger LOG = LoggerFactory.getLogger("goggleshead/e2e");
	private static final long CLIENT_TIMEOUT_SECONDS = 60;
	private static final int WORLD_LOAD_TIMEOUT_TICKS = 2 * 60 * 20;
	private static final int SCREENSHOT_TICKS = 5;
	private static final int KEY_HANDLED_TICKS = 2;

	private final Object tickLock = new Object();
	private long ticks;

	/** Called at the end of every client tick. */
	void onClientTick() {
		synchronized (tickLock) {
			ticks++;
			tickLock.notifyAll();
		}
	}

	/** Fails once no tick arrives for {@link #CLIENT_TIMEOUT_SECONDS}, however many ticks are awaited. */
	@Override
	public void waitTicks(int count) {
		long stallLimit = TimeUnit.SECONDS.toNanos(CLIENT_TIMEOUT_SECONDS);
		synchronized (tickLock) {
			long target = ticks + count;
			long lastSeen = ticks;
			long deadline = System.nanoTime() + stallLimit;
			while (ticks < target) {
				if (ticks != lastSeen) {
					lastSeen = ticks;
					deadline = System.nanoTime() + stallLimit;
				}
				if (System.nanoTime() > deadline) {
					throw new AssertionError("the client stopped ticking (none for " + CLIENT_TIMEOUT_SECONDS + " s)");
				}
				try {
					tickLock.wait(TimeUnit.SECONDS.toMillis(1));
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("interrupted while waiting for ticks", e);
				}
			}
		}
	}

	@Override
	public void waitFor(Predicate<Minecraft> condition, int timeoutTicks) {
		for (int waited = 0; waited <= timeoutTicks; waited++) {
			if (computeOnClient(condition::test)) {
				return;
			}
			waitTicks(1);
		}
		throw new AssertionError("condition not met within " + timeoutTicks + " ticks");
	}

	@Override
	public <T> T computeOnClient(Function<Minecraft, T> action) {
		Minecraft minecraft = Minecraft.getInstance();
		return await(minecraft.submit(() -> action.apply(minecraft)), "client");
	}

	/** Waits for an action submitted to a game thread and rethrows what it threw. */
	private static <T> T await(Future<T> result, String thread) {
		try {
			return result.get(CLIENT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof RuntimeException runtime) {
				throw runtime;
			}
			if (e.getCause() instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException(thread + " action failed", e.getCause());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("interrupted while waiting for the " + thread, e);
		} catch (TimeoutException e) {
			throw new AssertionError("the " + thread + " thread did not run the action in time", e);
		}
	}

	/** Like Fabric's test input: returns once the press has been handled by a client tick. */
	@Override
	public void pressKey(int keyCode) {
		runOnClient(minecraft -> KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(keyCode)));
		waitTicks(KEY_HANDLED_TICKS);
	}

	@Override
	public Path takeScreenshot(String name) {
		String fileName = name + ".png";
		runOnClient(minecraft -> Screenshot.grab(minecraft.gameDirectory, fileName,
				minecraft.gameRenderer.mainRenderTarget(), 1, message -> LOG.info(message.getString())));
		waitTicks(SCREENSHOT_TICKS);
		return computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("screenshots").resolve(fileName));
	}

	@Override
	public World createWorld() {
		runOnClient(minecraft -> {
			Screen parent = minecraft.gui.screen();
			CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(parent));
		});
		waitFor(minecraft -> minecraft.gui.screen() instanceof CreateWorldScreen);
		runOnClient(minecraft -> {
			CreateWorldScreen screen = (CreateWorldScreen) minecraft.gui.screen();
			useFlatQuietWorld(screen.getUiState());
			pressButton(screen, Component.translatable("selectWorld.create").getString());
		});
		waitFor(minecraft -> minecraft.player != null && minecraft.gui.screen() == null, WORLD_LOAD_TIMEOUT_TICKS);
		waitTicks(SCREENSHOT_TICKS);
		return new NeoForgeWorld();
	}

	/** The joined world; the integrated server runs on its own, so tasks can simply be submitted to it. */
	private final class NeoForgeWorld implements World {

		@Override
		public void runOnServer(Consumer<MinecraftServer> action) {
			MinecraftServer server = computeOnClient(Minecraft::getSingleplayerServer);
			await(server.submit(() -> action.accept(server)), "server");
		}

		@Override
		public void close() {
			leaveWorld();
		}
	}

	/** Same world settings as Fabric's client game tests: flat, fixed seed, no mobs, frozen time. */
	private static void useFlatQuietWorld(WorldCreationUiState creator) {
		Holder<WorldPreset> flat = creator.getSettings().worldgenLoadContext()
				.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT);
		creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(flat));
		creator.setSeed("1");
		creator.setGenerateStructures(false);
		creator.getGameRules().set(GameRules.ADVANCE_TIME, false, null);
		creator.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
		creator.getGameRules().set(GameRules.SPAWN_MOBS, false, null);
	}

	private static void pressButton(Screen screen, String label) {
		for (GuiEventListener child : screen.children()) {
			if (child instanceof Button button && label.equals(button.getMessage().getString())) {
				button.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
				return;
			}
		}
		throw new AssertionError("no '" + label + "' button on " + screen.getClass().getSimpleName());
	}

	private void leaveWorld() {
		runOnClient(minecraft -> {
			Component saving = Component.translatable("menu.savingLevel");
			minecraft.level.disconnect(saving);
			minecraft.disconnect(new GenericMessageScreen(saving), false);
		});
		waitFor(minecraft -> minecraft.level == null && minecraft.getSingleplayerServer() == null,
				WORLD_LOAD_TIMEOUT_TICKS);
		runOnClient(minecraft -> minecraft.gui.setScreen(new TitleScreen()));
	}

	@Override
	public Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}
}
