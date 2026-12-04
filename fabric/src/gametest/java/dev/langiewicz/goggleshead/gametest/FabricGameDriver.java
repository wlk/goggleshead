package dev.langiewicz.goggleshead.gametest;

import dev.langiewicz.goggleshead.e2e.GameDriver;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/** {@link GameDriver} on top of Fabric's client game test API. */
final class FabricGameDriver implements GameDriver {

	private final ClientGameTestContext context;

	FabricGameDriver(ClientGameTestContext context) {
		this.context = context;
	}

	@Override
	public void waitTicks(int ticks) {
		context.waitTicks(ticks);
	}

	@Override
	public void waitFor(Predicate<Minecraft> condition, int timeoutTicks) {
		context.waitFor(condition, timeoutTicks);
	}

	@Override
	public <T> T computeOnClient(Function<Minecraft, T> action) {
		return context.computeOnClient(action::apply);
	}

	@Override
	public void pressKey(int keyCode) {
		context.getInput().pressKey(keyCode);
	}

	@Override
	public Path takeScreenshot(String name) {
		return context.takeScreenshot(name);
	}

	@Override
	public World createWorld() {
		TestSingleplayerContext world = context.worldBuilder().create();
		context.waitFor(minecraft -> minecraft.player != null);
		return new FabricWorld(world);
	}

	@Override
	public Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	/**
	 * Fabric runs the integrated server in step with the test thread, so waiting on a task
	 * submitted to the server directly would deadlock; its test API schedules the work instead.
	 */
	private record FabricWorld(TestSingleplayerContext context) implements World {

		@Override
		public void runOnServer(Consumer<MinecraftServer> action) {
			context.getServer().runOnServer(action::accept);
		}

		@Override
		public void close() {
			context.close();
		}
	}
}
