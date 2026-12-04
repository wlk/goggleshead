package dev.langiewicz.goggleshead.gametest;

import dev.langiewicz.goggleshead.e2e.HeadTrackingScenario;
import dev.langiewicz.goggleshead.fabric.ModMenuIntegration;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * Runs the shared end-to-end scenario in a real Fabric client.
 *
 * <p>Run with {@code ./gradlew :fabric:runClientGameTest}; it opens a game window for about a minute.
 */
public final class HeadTrackingClientGameTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		new HeadTrackingScenario(new FabricGameDriver(context),
				parent -> new ModMenuIntegration().getModConfigScreenFactory().create(parent), "Fabric").run();
	}
}
