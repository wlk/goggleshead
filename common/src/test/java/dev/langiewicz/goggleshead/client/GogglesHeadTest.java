package dev.langiewicz.goggleshead.client;

import static org.junit.jupiter.api.Assertions.assertSame;

import dev.langiewicz.goggleshead.core.ViewAngles;
import org.junit.jupiter.api.Test;

class GogglesHeadTest {

	@Test
	void cameraViewIsUnchangedBeforeTheModIsInitialised() {
		ViewAngles entity = new ViewAngles(30, -10, 2);

		assertSame(entity, GogglesHead.cameraView(entity));
	}
}
