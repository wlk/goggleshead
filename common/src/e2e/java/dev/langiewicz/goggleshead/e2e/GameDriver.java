package dev.langiewicz.goggleshead.e2e;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/**
 * What the shared end-to-end scenario needs from a game client. Implemented on top of Fabric's
 * client game test API and, for NeoForge, on top of plain client tick events. Every method is
 * called from a test thread, never from the client thread.
 */
public interface GameDriver {

	int DEFAULT_TIMEOUT_TICKS = 30 * 20;

	/** Waits for this many client ticks. */
	void waitTicks(int ticks);

	/** Waits until {@code condition} holds on the client thread; fails after {@code timeoutTicks}. */
	void waitFor(Predicate<Minecraft> condition, int timeoutTicks);

	default void waitFor(Predicate<Minecraft> condition) {
		waitFor(condition, DEFAULT_TIMEOUT_TICKS);
	}

	/** Runs {@code action} on the client thread and returns its result. */
	<T> T computeOnClient(Function<Minecraft, T> action);

	default void runOnClient(Consumer<Minecraft> action) {
		computeOnClient(minecraft -> {
			action.accept(minecraft);
			return null;
		});
	}

	/** Presses and releases a key, as the player would. */
	void pressKey(int keyCode);

	/** Saves a screenshot and returns its path. */
	Path takeScreenshot(String name);

	/** Creates and joins a new singleplayer world (flat, no mobs); closing it returns to the title screen. */
	World createWorld();

	/** The game's config directory. */
	Path configDir();

	/** A joined singleplayer world. */
	interface World extends AutoCloseable {

		/** Runs {@code action} on the integrated server's thread and waits for it to finish. */
		void runOnServer(Consumer<MinecraftServer> action);

		@Override
		void close();
	}
}
