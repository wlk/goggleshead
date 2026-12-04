package dev.langiewicz.goggleshead.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.core.Axis;
import dev.langiewicz.goggleshead.core.AxisSettings;
import dev.langiewicz.goggleshead.core.AxisSource;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.TrackingMode;
import dev.langiewicz.goggleshead.fabric.ModMenuIntegration;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * End-to-end test in a real Minecraft client: fake goggles stream opentrack UDP to port 4242 and
 * the test checks that the player (PLAYER mode) or only the camera (CAMERA mode) follows the head.
 *
 * <p>Run with {@code ./gradlew runClientGameTest}; it opens a game window for about a minute.
 */
public final class HeadTrackingClientGameTest implements FabricClientGameTest {

	private static final Logger LOG = LoggerFactory.getLogger("goggleshead/gametest");
	private static final int SETTLE_TICKS = 10;
	private static final float TOLERANCE_DEGREES = 0.5F;
	private static final double ROLL_DEGREES = 15;
	private static final int OTHER_PORT = 4243;
	private static final HeadTrackingConfig DEFAULTS = HeadTrackingConfig.defaults();

	/** Snapshot of the view, read on the client thread. */
	private record View(float playerYaw, float playerPitch, float cameraYaw, float cameraPitch, float cameraLeftY) {

		static View of(Minecraft minecraft) {
			Camera camera = minecraft.gameRenderer.mainCamera();
			return new View(minecraft.player.getYRot(), minecraft.player.getXRot(),
					camera.yRot(), camera.xRot(), camera.leftVector().y());
		}
	}

	@Override
	@SuppressWarnings("try") // the world only needs to exist (and be closed) around the checks
	public void runTest(ClientGameTestContext context) {
		settingsScreenOpensFromModMenu(context);
		unreadableFileIsBackedUpOnReload(context);
		try (FakeGoggles goggles = FakeGoggles.start(HeadTrackingConfig.DEFAULT_PORT);
				TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitFor(minecraft -> minecraft.player != null);
			apply(context, goggles, DEFAULTS);

			headTurnsThePlayerInPlayerMode(context, goggles);
			recentreDoesNotMoveTheView(context, goggles);
			lookingPastTheVerticalLimitDoesNotDisplaceTheView(context, goggles);
			toggleKeyStopsAndResumesTracking(context, goggles);
			limitsAndSourcesApplyPerAxis(context, goggles);
			headOnlyMovesTheCameraInCameraMode(context, goggles);
		}
		changingThePortRestartsTheListener(context);
		LOG.info("Goggles head tracking end-to-end test passed");
	}

	private static void headTurnsThePlayerInPlayerMode(ClientGameTestContext context, FakeGoggles goggles) {
		goggles.look(0, 0, 0);
		View before = settle(context);

		goggles.look(30, 10, 0);
		View after = settle(context);

		expectNear("player yaw after turning head 30 deg right", before.playerYaw() + 30, after.playerYaw());
		expectNear("player pitch after looking 10 deg up", before.playerPitch() - 10, after.playerPitch());
		expectNear("camera follows player yaw", after.playerYaw(), after.cameraYaw());
	}

	private static void recentreDoesNotMoveTheView(ClientGameTestContext context, FakeGoggles goggles) {
		View before = settle(context);

		context.getInput().pressKey(InputConstants.KEY_R);
		View after = settle(context);

		expectNear("yaw unchanged by recentre", before.playerYaw(), after.playerYaw());
		expectNear("pitch unchanged by recentre", before.playerPitch(), after.playerPitch());

		goggles.look(20, 10, 0);
		View turned = settle(context);
		expectNear("yaw measured from the new centre", after.playerYaw() - 10, turned.playerYaw());
	}

	private static void lookingPastTheVerticalLimitDoesNotDisplaceTheView(ClientGameTestContext context,
			FakeGoggles goggles) {
		goggles.look(20, 10, 0);
		View before = settle(context);

		goggles.look(20, 130, 0); // 120 degrees further up than Minecraft allows
		View clamped = settle(context);
		goggles.look(20, 10, 0);
		View back = settle(context);

		expectNear("player pitch stops at the limit", -90, clamped.playerPitch());
		expectNear("player pitch returns with the head", before.playerPitch(), back.playerPitch());
	}

	private static void settingsScreenOpensFromModMenu(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.gui.setScreen(
				new ModMenuIntegration().getModConfigScreenFactory().create(minecraft.gui.screen())));
		context.waitTicks(SETTLE_TICKS);
		String title = context.computeOnClient(minecraft -> minecraft.gui.screen().getTitle().getString());
		Path screenshot = context.takeScreenshot("goggleshead-settings");
		LOG.info("Settings screenshot: {}", screenshot);
		context.runOnClient(minecraft -> minecraft.gui.screen().onClose());
		if (!"Goggles Head Tracking".equals(title)) {
			throw new AssertionError("Mod Menu opened '" + title + "' instead of the settings screen");
		}
		LOG.info("OK settings screen opens from Mod Menu");
	}

	private static void unreadableFileIsBackedUpOnReload(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(GogglesHead.MOD_ID + ".json");
		Path backup = file.resolveSibling(file.getFileName() + ".bak");
		String broken = "{ \"port\": 4242, not json";
		try {
			Files.writeString(file, broken);
			String message = context.computeOnClient(minecraft -> GogglesHead.reloadConfig().getString());
			if (!broken.equals(Files.readString(backup)) || !Files.readString(file).contains("\"port\": 4242")) {
				throw new AssertionError("unreadable config was not backed up and rewritten");
			}
			if (!message.contains("warning")) {
				throw new AssertionError("reload did not report the unreadable file: " + message);
			}
			LOG.info("OK unreadable config backed up to {} ({})", backup.getFileName(), message);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void toggleKeyStopsAndResumesTracking(ClientGameTestContext context, FakeGoggles goggles) {
		goggles.look(0, 0, 0);
		View before = settle(context);

		context.getInput().pressKey(InputConstants.KEY_H);
		goggles.look(40, 0, 0);
		View off = settle(context);
		context.getInput().pressKey(InputConstants.KEY_H);
		View on = settle(context);

		expectNear("head ignored while toggled off", before.playerYaw(), off.playerYaw());
		expectNear("toggling on does not jump the view", off.playerYaw(), on.playerYaw());
		if (!context.computeOnClient(minecraft -> GogglesHead.isEnabled())) {
			throw new AssertionError("tracking should be on again after pressing H twice");
		}
	}

	private static void limitsAndSourcesApplyPerAxis(ClientGameTestContext context, FakeGoggles goggles) {
		HeadTrackingConfig limited = DEFAULTS.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withLimits(-20, 20))
				.build();
		apply(context, goggles, limited);
		View centred = settle(context);
		goggles.look(60, 0, 0);
		View clamped = settle(context);
		expectNear("yaw stops at the 20 deg limit", centred.playerYaw() + 20, clamped.playerYaw());

		HeadTrackingConfig rollTurns = DEFAULTS.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withSource(AxisSource.ROLL))
				.build();
		apply(context, goggles, rollTurns);
		View straight = settle(context);
		goggles.look(30, 0, 12);
		View tilted = settle(context);
		expectNear("head roll turns the player when yaw is driven by roll", straight.playerYaw() + 12,
				tilted.playerYaw());
	}

	private static void headOnlyMovesTheCameraInCameraMode(ClientGameTestContext context, FakeGoggles goggles) {
		HeadTrackingConfig camera = DEFAULTS.toBuilder()
				.mode(TrackingMode.CAMERA)
				.axis(Axis.ROLL, AxisSettings.defaultsFor(Axis.ROLL).withSource(AxisSource.ROLL))
				.build();
		apply(context, goggles, camera);
		View centred = settle(context);

		goggles.look(25, -20, ROLL_DEGREES);
		View looked = settle(context);
		Path screenshot = context.takeScreenshot("goggleshead-camera-mode-roll");
		LOG.info("Camera-mode screenshot: {}", screenshot);

		expectNear("player yaw untouched in camera mode", centred.playerYaw(), looked.playerYaw());
		expectNear("player pitch untouched in camera mode", centred.playerPitch(), looked.playerPitch());
		expectNear("camera yaw = player yaw + head yaw", looked.playerYaw() + 25, looked.cameraYaw());
		expectNear("camera pitch = player pitch - head pitch", looked.playerPitch() + 20, looked.cameraPitch());
		// Rolling the head right lifts the left edge of the view; looking down shortens that lift by cos(pitch).
		double expectedLeftY = Math.sin(Math.toRadians(ROLL_DEGREES)) * Math.cos(Math.toRadians(looked.cameraPitch()));
		expectNear("camera roll (left edge lift)", (float) expectedLeftY, looked.cameraLeftY(), 0.005F);
	}

	private static void changingThePortRestartsTheListener(ClientGameTestContext context) {
		HeadTrackingConfig otherPort = DEFAULTS.toBuilder().port(OTHER_PORT).build();
		context.runOnClient(minecraft -> GogglesHead.saveConfig(otherPort));
		try (FakeGoggles goggles = FakeGoggles.start(OTHER_PORT)) {
			goggles.look(0, 0, 0);
			context.waitFor(minecraft -> GogglesHead.isReceivingPoses(), 2 * 20);
			LOG.info("OK listener restarted on port {}", OTHER_PORT);
		} finally {
			context.runOnClient(minecraft -> GogglesHead.saveConfig(DEFAULTS));
		}
	}

	/** Saves {@code config} like the settings screen does; the head must be straight because saving recentres. */
	private static void apply(ClientGameTestContext context, FakeGoggles goggles, HeadTrackingConfig config) {
		goggles.look(0, 0, 0);
		context.waitTicks(2);
		context.runOnClient(minecraft -> GogglesHead.saveConfig(config));
	}

	private static View settle(ClientGameTestContext context) {
		context.waitTicks(SETTLE_TICKS);
		return context.computeOnClient(View::of);
	}

	private static void expectNear(String what, float expected, float actual) {
		expectNear(what, expected, actual, TOLERANCE_DEGREES);
	}

	private static void expectNear(String what, float expected, float actual, float tolerance) {
		if (Math.abs(expected - actual) > tolerance) {
			throw new AssertionError(what + ": expected " + expected + " but was " + actual);
		}
		LOG.info("OK {}: expected {}, got {}", what, expected, actual);
	}
}
