package dev.langiewicz.goggleshead.e2e;

import com.mojang.blaze3d.platform.InputConstants;
import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.core.Axis;
import dev.langiewicz.goggleshead.core.AxisSettings;
import dev.langiewicz.goggleshead.core.AxisSource;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.TrackingMode;
import eu.midnightdust.lib.config.MidnightConfigScreen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.UnaryOperator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * End-to-end checks in a real Minecraft client, shared by both loaders: a fake tracker streams
 * opentrack UDP and the scenario checks that the player (PLAYER mode) or only the camera (CAMERA
 * mode) follows the head, that settings apply live, and that the settings screen opens from the
 * loader's mod list. Fabric runs it from a client game test, NeoForge from a test mod; each
 * provides a {@link GameDriver}.
 */
public final class HeadTrackingScenario {

	private static final Logger LOG = LoggerFactory.getLogger("goggleshead/e2e");
	private static final int SETTLE_TICKS = 10;
	private static final float TOLERANCE_DEGREES = 0.5F;
	private static final double ROLL_DEGREES = 15;
	/** Tolerance for {@link View#cameraLeftY()}, a vector component rather than an angle. */
	private static final float ROLL_TOLERANCE = 0.005F;
	private static final int OTHER_PORT = 4243;
	private static final HeadTrackingConfig DEFAULTS = HeadTrackingConfig.defaults();
	private static final int TICKS_PER_SECOND = 20;
	private static final String SETTINGS_TITLE = "Goggles Head Tracking";
	private static final List<String> SETTINGS_TABS = List.of("general", "yaw", "pitch", "roll");
	private static final int TAB_SETTLE_TICKS = 3;
	private static final String POLISH = "pl_pl";
	private static final String GENERAL_TAB = GogglesHead.MOD_ID + ".midnightconfig.category.general";
	private static final String RELOADED_WITH_PROBLEMS = GogglesHead.MOD_ID + ".message.reloaded_with_problems";

	private final GameDriver driver;
	private final UnaryOperator<Screen> settingsFromModList;
	private final String loader;

	/** Snapshot of the view, read on the client thread. */
	private record View(float playerYaw, float playerPitch, float cameraYaw, float cameraPitch, float cameraLeftY) {

		static View of(Minecraft minecraft) {
			Camera camera = minecraft.gameRenderer.mainCamera();
			return new View(minecraft.player.getYRot(), minecraft.player.getXRot(),
					camera.yRot(), camera.xRot(), camera.leftVector().y());
		}
	}

	/**
	 * @param driver controls the game client
	 * @param settingsFromModList opens the settings screen the way the loader's mod list does (Mod
	 *     Menu on Fabric, the mods screen on NeoForge), given the parent screen
	 * @param loader loader name for the log
	 */
	public HeadTrackingScenario(GameDriver driver, UnaryOperator<Screen> settingsFromModList, String loader) {
		this.driver = driver;
		this.settingsFromModList = settingsFromModList;
		this.loader = loader;
	}

	/** Runs every check; throws {@link AssertionError} on the first failure. */
	public void run() {
		settingsScreenOpensFromModList();
		settingsFollowTheGameLanguage();
		unreadableFileIsBackedUpOnReload();
		try (FakeTracker tracker = FakeTracker.start(HeadTrackingConfig.DEFAULT_PORT);
				GameDriver.World world = driver.createWorld()) {
			driver.waitFor(minecraft -> minecraft.player != null);
			apply(tracker, DEFAULTS);

			headTurnsThePlayerInPlayerMode(tracker);
			recentreDoesNotMoveTheView(tracker);
			lookingPastTheVerticalLimitDoesNotDisplaceTheView(tracker);
			toggleKeyStopsAndResumesTracking(tracker);
			limitsAndSourcesApplyPerAxis(tracker);
			headOnlyMovesTheCameraInCameraMode(tracker);
			headStillMovesTheCameraInBed(tracker, world);
			switchingTheModOffLeavesTheGameAlone(tracker);
		}
		changingThePortRestartsTheListener();
		LOG.info("Goggles head tracking end-to-end test passed on {}", loader);
	}

	private void headTurnsThePlayerInPlayerMode(FakeTracker tracker) {
		tracker.look(0, 0, 0);
		View before = settle();

		tracker.look(30, 10, 0);
		View after = settle();

		expectNear("player yaw after turning head 30 deg right", before.playerYaw() + 30, after.playerYaw());
		expectNear("player pitch after looking 10 deg up", before.playerPitch() - 10, after.playerPitch());
		expectNear("camera follows player yaw", after.playerYaw(), after.cameraYaw());
	}

	private void recentreDoesNotMoveTheView(FakeTracker tracker) {
		View before = settle();

		driver.pressKey(InputConstants.KEY_R);
		View after = settle();

		expectNear("yaw unchanged by recentre", before.playerYaw(), after.playerYaw());
		expectNear("pitch unchanged by recentre", before.playerPitch(), after.playerPitch());

		tracker.look(20, 10, 0);
		View turned = settle();
		expectNear("yaw measured from the new centre", after.playerYaw() - 10, turned.playerYaw());
	}

	private void lookingPastTheVerticalLimitDoesNotDisplaceTheView(FakeTracker tracker) {
		tracker.look(20, 10, 0);
		View before = settle();

		tracker.look(20, 130, 0); // 120 degrees further up than Minecraft allows
		View clamped = settle();
		tracker.look(20, 10, 0);
		View back = settle();

		expectNear("player pitch stops at the limit", -90, clamped.playerPitch());
		expectNear("player pitch returns with the head", before.playerPitch(), back.playerPitch());
	}

	private void settingsScreenOpensFromModList() {
		String title = openSettingsFromModList("goggleshead-settings");
		if (!SETTINGS_TITLE.equals(title)) {
			throw new AssertionError("the mod list opened '" + title + "' instead of the settings screen");
		}
		LOG.info("OK settings screen opens from the mod list");
	}

	/** English is the fallback; a game switched to Polish shows the Polish texts. */
	private void settingsFollowTheGameLanguage() {
		String original = driver.computeOnClient(minecraft -> minecraft.getLanguageManager().getSelected());
		String originalTab = driver.computeOnClient(minecraft -> I18n.get(GENERAL_TAB));
		switchLanguage(POLISH);
		try {
			expectText("settings tab in Polish", "Ogólne", GENERAL_TAB);
			String title = openSettingsFromModList("goggleshead-settings-pl");
			if (!SETTINGS_TITLE.equals(title)) {
				throw new AssertionError("the Polish mod list opened '" + title + "' instead of the settings screen");
			}
		} finally {
			switchLanguage(original);
		}
		expectText("settings tab back in the original language", originalTab, GENERAL_TAB);
	}

	/**
	 * Opens the settings screen, screenshots every tab ({@code <prefix>-<tab>.png}, also used in the
	 * README), closes it again and returns its title.
	 */
	private String openSettingsFromModList(String screenshotPrefix) {
		driver.runOnClient(minecraft -> minecraft.gui.setScreen(
				settingsFromModList.apply(minecraft.gui.screen())));
		driver.waitTicks(SETTLE_TICKS);
		String title = driver.computeOnClient(minecraft -> minecraft.gui.screen().getTitle().getString());
		List<String> tabs = driver.computeOnClient(minecraft -> settingsScreen(minecraft).tabs.keySet().stream()
				.map(key -> key.substring(key.lastIndexOf('.') + 1)) // keys are <mod>.midnightconfig.category.<tab>
				.toList());
		if (!SETTINGS_TABS.equals(tabs)) {
			throw new AssertionError("settings tabs are " + tabs + ", expected " + SETTINGS_TABS);
		}
		for (int index = 0; index < tabs.size(); index++) {
			int tab = index;
			driver.runOnClient(minecraft -> settingsScreen(minecraft).tabNavigation.selectTab(tab, false));
			driver.waitTicks(TAB_SETTLE_TICKS);
			Path screenshot = driver.takeScreenshot(screenshotPrefix + "-" + tabs.get(index));
			LOG.info("Settings screenshot: {}", screenshot);
		}
		driver.runOnClient(minecraft -> minecraft.gui.screen().onClose());
		return title;
	}

	private static MidnightConfigScreen settingsScreen(Minecraft minecraft) {
		if (minecraft.gui.screen() instanceof MidnightConfigScreen screen) {
			return screen;
		}
		throw new AssertionError("expected the settings screen, found " + minecraft.gui.screen());
	}

	/** Like the language screen, without saving the options file. */
	private void switchLanguage(String code) {
		CompletableFuture<Void> reload = driver.computeOnClient(minecraft -> {
			minecraft.getLanguageManager().setSelected(code);
			minecraft.options.languageCode = code;
			return minecraft.reloadResourcePacks();
		});
		driver.waitFor(minecraft -> reload.isDone() && minecraft.gui.overlay() == null);
		reload.join(); // throws if the reload failed
	}

	private void expectText(String what, String expected, String key) {
		String actual = driver.computeOnClient(minecraft -> I18n.get(key));
		if (!expected.equals(actual)) {
			throw new AssertionError(what + ": expected '" + expected + "' but was '" + actual + "'");
		}
		LOG.info("OK {}: {}", what, actual);
	}

	private void unreadableFileIsBackedUpOnReload() {
		Path file = driver.configDir().resolve(GogglesHead.MOD_ID + ".json");
		Path backup = file.resolveSibling(file.getFileName() + ".bak");
		String broken = "{ \"port\": 4242, not json";
		try {
			Files.writeString(file, broken);
			Component message = driver.computeOnClient(minecraft -> GogglesHead.reloadConfig());
			if (!broken.equals(Files.readString(backup)) || !Files.readString(file).contains("\"port\": 4242")) {
				throw new AssertionError("unreadable config was not backed up and rewritten");
			}
			// Compare the key, not the text: the game may run in any language.
			if (!(message.getContents() instanceof TranslatableContents reported)
					|| !RELOADED_WITH_PROBLEMS.equals(reported.getKey())) {
				throw new AssertionError("reload did not report the unreadable file: " + message);
			}
			LOG.info("OK unreadable config backed up to {} ({})", backup.getFileName(), reported.getKey());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void toggleKeyStopsAndResumesTracking(FakeTracker tracker) {
		tracker.look(0, 0, 0);
		View before = settle();

		driver.pressKey(InputConstants.KEY_H);
		tracker.look(40, 0, 0);
		View off = settle();
		driver.pressKey(InputConstants.KEY_H);
		View on = settle();

		expectNear("head ignored while toggled off", before.playerYaw(), off.playerYaw());
		expectNear("toggling on does not jump the view", off.playerYaw(), on.playerYaw());
		if (!driver.computeOnClient(minecraft -> GogglesHead.isEnabled())) {
			throw new AssertionError("tracking should be on again after pressing H twice");
		}
	}

	private void limitsAndSourcesApplyPerAxis(FakeTracker tracker) {
		HeadTrackingConfig limited = DEFAULTS.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withLimits(-20, 20))
				.build();
		apply(tracker, limited);
		View centred = settle();
		tracker.look(60, 0, 0);
		View clamped = settle();
		expectNear("yaw stops at the 20 deg limit", centred.playerYaw() + 20, clamped.playerYaw());

		HeadTrackingConfig rollTurns = DEFAULTS.toBuilder()
				.axis(Axis.YAW, AxisSettings.defaultsFor(Axis.YAW).withSource(AxisSource.ROLL))
				.build();
		apply(tracker, rollTurns);
		View straight = settle();
		tracker.look(30, 0, 12);
		View tilted = settle();
		expectNear("head roll turns the player when yaw is driven by roll", straight.playerYaw() + 12,
				tilted.playerYaw());
	}

	private void headOnlyMovesTheCameraInCameraMode(FakeTracker tracker) {
		HeadTrackingConfig camera = DEFAULTS.toBuilder()
				.mode(TrackingMode.CAMERA)
				.axis(Axis.ROLL, AxisSettings.defaultsFor(Axis.ROLL).withSource(AxisSource.ROLL))
				.build();
		apply(tracker, camera);
		View centred = settle();

		tracker.look(25, -20, ROLL_DEGREES);
		View looked = settle();
		Path screenshot = driver.takeScreenshot("goggleshead-camera-mode-roll");
		LOG.info("Camera-mode screenshot: {}", screenshot);

		expectNear("player yaw untouched in camera mode", centred.playerYaw(), looked.playerYaw());
		expectNear("player pitch untouched in camera mode", centred.playerPitch(), looked.playerPitch());
		expectNear("camera yaw = player yaw + head yaw", looked.playerYaw() + 25, looked.cameraYaw());
		expectNear("camera pitch = player pitch - head pitch", looked.playerPitch() + 20, looked.cameraPitch());
		expectNear("camera roll (left edge lift)", leftEdgeLift(looked), looked.cameraLeftY(), ROLL_TOLERANCE);
	}

	/** The camera must follow the head in bed too, where the game points it along the bed, not the player's way. */
	private void headStillMovesTheCameraInBed(FakeTracker tracker, GameDriver.World world) {
		tracker.look(25, -20, ROLL_DEGREES); // camera mode is still applied from the previous check
		try (Bedtime bedtime = Bedtime.goToBed(driver, world)) {
			View lying = settle();
			bedtime.expectAsleep();
			LOG.info("In-bed screenshot: {}", driver.takeScreenshot("goggleshead-camera-mode-in-bed"));

			expectNear("camera yaw in bed = bed direction + head yaw", Bedtime.CAMERA_YAW_IN_BED + 25,
					lying.cameraYaw());
			expectNear("camera pitch in bed = -head pitch", 20, lying.cameraPitch());
			expectNear("camera roll in bed (left edge lift)", leftEdgeLift(lying), lying.cameraLeftY(), ROLL_TOLERANCE);
		}
	}

	/** Rolling the head right lifts the left edge of the view; looking down shortens that lift by cos(pitch). */
	private static float leftEdgeLift(View view) {
		return (float) (Math.sin(Math.toRadians(ROLL_DEGREES)) * Math.cos(Math.toRadians(view.cameraPitch())));
	}

	private void switchingTheModOffLeavesTheGameAlone(FakeTracker tracker) {
		apply(tracker, DEFAULTS.withModEnabled(false));
		View before = settle();

		tracker.look(40, 15, ROLL_DEGREES);
		driver.pressKey(InputConstants.KEY_H);
		driver.pressKey(InputConstants.KEY_R);
		View after = settle();
		// The dropped presses show "the mod is switched off" in the action bar.
		LOG.info("Mod-off screenshot: {}", driver.takeScreenshot("goggleshead-mod-off-keys"));

		expectNear("player yaw untouched while the mod is off", before.playerYaw(), after.playerYaw());
		expectNear("player pitch untouched while the mod is off", before.playerPitch(), after.playerPitch());
		expectNear("camera yaw = player yaw while the mod is off", after.playerYaw(), after.cameraYaw());
		expectNear("camera pitch = player pitch while the mod is off", after.playerPitch(), after.cameraPitch());
		expectNear("no camera roll while the mod is off", 0, after.cameraLeftY(), ROLL_TOLERANCE);
		expectPortFree(HeadTrackingConfig.DEFAULT_PORT);
		if (!driver.computeOnClient(minecraft -> GogglesHead.currentConfig().orElseThrow().enabled())) {
			throw new AssertionError("the toggle key changed the settings while the mod was off");
		}

		apply(tracker, DEFAULTS);
		driver.waitFor(minecraft -> GogglesHead.isReceivingPoses(), 2 * TICKS_PER_SECOND);
		LOG.info("OK tracking resumes when the mod is switched back on");
	}

	private static void expectPortFree(int port) {
		InetAddress loopback = InetAddress.ofLiteral(HeadTrackingConfig.DEFAULT_BIND_ADDRESS);
		try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress(loopback, port))) {
			LOG.info("OK UDP port {} is free while the mod is off", socket.getLocalPort());
		} catch (SocketException e) {
			throw new AssertionError("the mod still holds UDP port " + port + " while switched off", e);
		}
	}

	private void changingThePortRestartsTheListener() {
		HeadTrackingConfig otherPort = DEFAULTS.toBuilder().port(OTHER_PORT).build();
		driver.runOnClient(minecraft -> GogglesHead.saveConfig(otherPort));
		try (FakeTracker tracker = FakeTracker.start(OTHER_PORT)) {
			tracker.look(0, 0, 0);
			driver.waitFor(minecraft -> GogglesHead.isReceivingPoses(), 2 * TICKS_PER_SECOND);
			LOG.info("OK listener restarted on port {}", OTHER_PORT);
		} finally {
			driver.runOnClient(minecraft -> GogglesHead.saveConfig(DEFAULTS));
		}
	}

	/** Saves {@code config} like the settings screen does; the head must be straight because saving recentres. */
	private void apply(FakeTracker tracker, HeadTrackingConfig config) {
		tracker.look(0, 0, 0);
		driver.waitTicks(2);
		driver.runOnClient(minecraft -> GogglesHead.saveConfig(config));
	}

	private View settle() {
		driver.waitTicks(SETTLE_TICKS);
		return driver.computeOnClient(View::of);
	}

	private void expectNear(String what, float expected, float actual) {
		expectNear(what, expected, actual, TOLERANCE_DEGREES);
	}

	private void expectNear(String what, float expected, float actual, float tolerance) {
		if (Math.abs(expected - actual) > tolerance) {
			throw new AssertionError(what + ": expected " + expected + " but was " + actual);
		}
		LOG.info("OK {}: expected {}, got {}", what, expected, actual);
	}
}
