package dev.langiewicz.goggleshead.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.langiewicz.goggleshead.core.Axis;
import dev.langiewicz.goggleshead.core.AxisSettings;
import dev.langiewicz.goggleshead.core.AxisSource;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.TrackingMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GogglesHeadConfigTest {

	@AfterEach
	void restoreDefaults() {
		GogglesHeadConfig.store(HeadTrackingConfig.defaults());
	}

	@Test
	void fieldDefaultsMatchTheCoreDefaults() {
		assertEquals(HeadTrackingConfig.defaults(), GogglesHeadConfig.snapshot());
	}

	@Test
	void storeAndSnapshotRoundTripEveryValue() {
		HeadTrackingConfig custom = HeadTrackingConfig.defaults().toBuilder()
				.modEnabled(false)
				.enabled(false)
				.mode(TrackingMode.CAMERA)
				.bindAddress("::1")
				.port(5555)
				.smoothingMs(25)
				.timeoutMs(900)
				.axis(Axis.YAW, new AxisSettings(AxisSource.PITCH, 1.5, true, -45, 30))
				.axis(Axis.PITCH, new AxisSettings(AxisSource.ROLL, 0.5, true, -10, 20))
				.axis(Axis.ROLL, new AxisSettings(AxisSource.YAW, 2, false, -15, 15))
				.build();

		GogglesHeadConfig.store(custom);

		assertEquals(custom, GogglesHeadConfig.snapshot());
	}

	@Test
	void annotationConstantsMirrorTheCoreLimits() {
		assertEquals(Axis.YAW.limit(), GogglesHeadConfig.YAW_LIMIT);
		assertEquals(Axis.PITCH.limit(), GogglesHeadConfig.PITCH_LIMIT);
		assertEquals(Axis.ROLL.limit(), GogglesHeadConfig.ROLL_LIMIT);
		assertEquals(AxisSettings.MAX_SCALE, GogglesHeadConfig.MAX_SCALE);
	}
}
