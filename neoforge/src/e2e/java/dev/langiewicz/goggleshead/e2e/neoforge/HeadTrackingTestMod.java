package dev.langiewicz.goggleshead.e2e.neoforge;

import dev.langiewicz.goggleshead.client.GogglesHead;
import dev.langiewicz.goggleshead.e2e.HeadTrackingScenario;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Test-only mod that runs the shared end-to-end scenario in a real NeoForge client once the game
 * has loaded, then quits the game: exit code 0 when every check passed, 1 otherwise.
 *
 * <p>Run with {@code ./gradlew :neoforge:runE2e}; it opens a game window for about a minute.
 */
@Mod(value = HeadTrackingTestMod.MOD_ID, dist = Dist.CLIENT)
public final class HeadTrackingTestMod {

	static final String MOD_ID = "goggleshead_e2e";
	private static final Logger LOG = LoggerFactory.getLogger("goggleshead/e2e");

	private final NeoForgeGameDriver driver = new NeoForgeGameDriver();
	private final AtomicBoolean started = new AtomicBoolean();

	public HeadTrackingTestMod() {
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> driver.onClientTick());
		NeoForge.EVENT_BUS.addListener(this::onScreenOpening);
	}

	/** Starts on the first screen: the title screen, or the accessibility onboarding on a fresh game directory. */
	private void onScreenOpening(ScreenEvent.Opening event) {
		if (started.compareAndSet(false, true)) {
			Thread thread = new Thread(this::runScenario, "goggleshead-e2e");
			thread.setDaemon(true);
			thread.start();
		}
	}

	@SuppressWarnings({"PMD.AvoidCatchingThrowable", "PMD.DoNotTerminateVM"}) // report any failure as the exit code
	private void runScenario() {
		int exitCode = 1;
		try {
			driver.waitFor(minecraft -> minecraft.gui.overlay() == null && minecraft.gui.screen() != null);
			driver.runOnClient(HeadTrackingTestMod::prepareGame);
			driver.waitFor(minecraft -> minecraft.gui.screen() instanceof TitleScreen);
			new HeadTrackingScenario(driver, HeadTrackingTestMod::settingsFromModList, "NeoForge").run();
			exitCode = 0;
		} catch (Throwable failure) {
			LOG.error("Goggles head tracking end-to-end test FAILED", failure);
		}
		if (exitCode == 0) {
			driver.runOnClient(minecraft -> minecraft.stop());
		} else {
			System.exit(exitCode);
		}
	}

	/**
	 * Like Fabric's client game tests: skip first-launch screens (a fresh game directory, as on CI,
	 * opens the accessibility onboarding instead of the title screen) and keep a background test
	 * window from opening the pause menu.
	 */
	private static void prepareGame(Minecraft minecraft) {
		minecraft.options.pauseOnLostFocus = false;
		if (!(minecraft.gui.screen() instanceof TitleScreen)) {
			LOG.info("Skipping first-launch screen {}", minecraft.gui.screen().getClass().getSimpleName());
			minecraft.options.onboardingAccessibilityFinished();
			minecraft.gui.setScreen(new TitleScreen());
		}
	}

	/** Opens the settings screen exactly like the "Config" button of NeoForge's mod list. */
	private static Screen settingsFromModList(Screen parent) {
		ModContainer container = ModList.get().getModContainerById(GogglesHead.MOD_ID).orElseThrow();
		return IConfigScreenFactory.getForMod(container.getModInfo())
				.orElseThrow(() -> new AssertionError("no config screen registered with NeoForge"))
				.createScreen(container, parent);
	}
}
