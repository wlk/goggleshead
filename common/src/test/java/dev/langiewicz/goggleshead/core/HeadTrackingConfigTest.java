package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeadTrackingConfigTest {

	private static final HeadTrackingConfig DEFAULTS = HeadTrackingConfig.defaults();

	@Test
	void defaultsMatchShramkoGogglesLinkOutput() {
		assertTrue(DEFAULTS.modEnabled());
		assertTrue(DEFAULTS.enabled());
		assertEquals("127.0.0.1", DEFAULTS.bindAddress());
		assertEquals(4242, DEFAULTS.port());
		assertEquals(TrackingMode.PLAYER, DEFAULTS.mode());
		assertEquals(AxisSettings.defaultsFor(Axis.YAW), DEFAULTS.axis(Axis.YAW));
		assertEquals(AxisSettings.defaultsFor(Axis.PITCH), DEFAULTS.axis(Axis.PITCH));
		assertEquals(AxisSettings.defaultsFor(Axis.ROLL), DEFAULTS.axis(Axis.ROLL));
	}

	@Test
	void defaultsPassValidationWithoutWarnings() {
		HeadTrackingConfig.Validated result = DEFAULTS.validate();

		assertEquals(DEFAULTS, result.config());
		assertTrue(result.warnings().isEmpty());
	}

	@Test
	void invalidPortFallsBackToDefaultWithWarning() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().port(70000).build().validate();

		assertEquals(4242, result.config().port());
		assertEquals(1, result.warnings().size());
		assertTrue(result.warnings().get(0).contains("port"));
	}

	@Test
	void blankBindAddressAndNullModeFallBack() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().bindAddress("  ").mode(null).build().validate();

		assertEquals("127.0.0.1", result.config().bindAddress());
		assertEquals(TrackingMode.PLAYER, result.config().mode());
		assertEquals(2, result.warnings().size());
	}

	@Test
	void hostNamesAreRejectedToAvoidDnsLookups() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().bindAddress("localhost").build().validate();

		assertEquals("127.0.0.1", result.config().bindAddress());
		assertEquals(1, result.warnings().size());
	}

	@Test
	void ipv6LoopbackIsAcceptedSilently() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().bindAddress("::1").build().validate();

		assertEquals("::1", result.config().bindAddress());
		assertTrue(result.warnings().isEmpty());
	}

	@Test
	void networkBindIsKeptButWarnedAbout() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().bindAddress("0.0.0.0").build().validate();

		assertEquals("0.0.0.0", result.config().bindAddress());
		assertEquals(1, result.warnings().size());
		assertTrue(result.warnings().get(0).contains("network"));
	}

	@Test
	void invalidAxisSettingsAreFixedPerAxis() {
		HeadTrackingConfig bad = DEFAULTS.toBuilder()
				.axis(Axis.YAW, DEFAULTS.axis(Axis.YAW).withScale(-1))
				.axis(Axis.PITCH, null)
				.build();

		HeadTrackingConfig.Validated result = bad.validate();

		assertEquals(AxisSettings.defaultsFor(Axis.YAW), result.config().axis(Axis.YAW));
		assertEquals(AxisSettings.defaultsFor(Axis.PITCH), result.config().axis(Axis.PITCH));
		assertEquals(2, result.warnings().size());
	}

	@Test
	void timingValuesAreBounded() {
		HeadTrackingConfig.Validated result = DEFAULTS.toBuilder().smoothingMs(-1).timeoutMs(5).build().validate();

		assertEquals(DEFAULTS.smoothingMs(), result.config().smoothingMs());
		assertEquals(DEFAULTS.timeoutMs(), result.config().timeoutMs());
		assertEquals(2, result.warnings().size());
	}

	@Test
	void rangeLimitsThemselvesAreAccepted() {
		HeadTrackingConfig low = DEFAULTS.toBuilder().port(1).smoothingMs(0).timeoutMs(50).build();
		HeadTrackingConfig high = DEFAULTS.toBuilder().port(65_535).smoothingMs(1000).timeoutMs(60_000).build();

		assertTrue(low.validate().warnings().isEmpty());
		assertTrue(high.validate().warnings().isEmpty());
	}

	@Test
	void valuesJustOutsideTheLimitsAreRejected() {
		HeadTrackingConfig below = DEFAULTS.toBuilder().port(0).smoothingMs(-0.001).timeoutMs(49).build();
		HeadTrackingConfig above = DEFAULTS.toBuilder().port(65_536).smoothingMs(1000.001).timeoutMs(60_001).build();

		assertEquals(3, below.validate().warnings().size());
		assertEquals(3, above.validate().warnings().size());
	}

	@Test
	void validCustomValuesAreKept() {
		HeadTrackingConfig custom = DEFAULTS.toBuilder()
				.modEnabled(false)
				.enabled(false)
				.bindAddress("127.0.0.2")
				.port(5555)
				.mode(TrackingMode.CAMERA)
				.axis(Axis.YAW, new AxisSettings(AxisSource.PITCH, 1.5, true, -45, 30))
				.axis(Axis.PITCH, new AxisSettings(AxisSource.YAW, 0.5, true, -10, 20))
				.axis(Axis.ROLL, new AxisSettings(AxisSource.ROLL, 2, true, -15, 15))
				.smoothingMs(0)
				.timeoutMs(2000)
				.build();

		HeadTrackingConfig.Validated result = custom.validate();

		assertEquals(custom, result.config());
		assertTrue(result.warnings().isEmpty());
	}

	@Test
	void withEnabledReturnsNewInstanceAndLeavesOriginalUntouched() {
		HeadTrackingConfig disabled = DEFAULTS.withEnabled(false);

		assertNotSame(DEFAULTS, disabled);
		assertFalse(disabled.enabled());
		assertTrue(DEFAULTS.enabled());
		assertEquals(DEFAULTS.port(), disabled.port());
	}

	@Test
	void withModEnabledReturnsNewInstanceAndLeavesOriginalUntouched() {
		HeadTrackingConfig off = DEFAULTS.withModEnabled(false);

		assertNotSame(DEFAULTS, off);
		assertFalse(off.modEnabled());
		assertTrue(off.enabled());
		assertTrue(DEFAULTS.modEnabled());
	}

	@Test
	void timeoutIsAlsoAvailableInNanoseconds() {
		HeadTrackingConfig config = DEFAULTS.toBuilder().timeoutMs(750).build();

		assertEquals(750_000_000L, config.timeoutNanos());
	}

	@Test
	void configsThatDifferOnlyInTheTrackingSwitchAreSameExceptEnabled() {
		assertTrue(DEFAULTS.sameExceptEnabled(DEFAULTS));
		assertTrue(DEFAULTS.sameExceptEnabled(DEFAULTS.withEnabled(false)));
		assertTrue(DEFAULTS.withEnabled(false).sameExceptEnabled(DEFAULTS));
		assertFalse(DEFAULTS.sameExceptEnabled(DEFAULTS.withModEnabled(false)));
		assertFalse(DEFAULTS.sameExceptEnabled(DEFAULTS.toBuilder().smoothingMs(0).build()));
		assertFalse(DEFAULTS.sameExceptEnabled(DEFAULTS.toBuilder().enabled(false).port(4243).build()));
	}

	@Test
	void listenerAddressComparison() {
		assertTrue(DEFAULTS.sameListener(DEFAULTS.toBuilder().mode(TrackingMode.CAMERA).build()));
		assertFalse(DEFAULTS.sameListener(DEFAULTS.toBuilder().port(4243).build()));
		assertFalse(DEFAULTS.sameListener(DEFAULTS.toBuilder().bindAddress("::1").build()));
	}
}
