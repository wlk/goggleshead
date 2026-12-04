package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AxisSettingsTest {

	private static final AxisSettings YAW = AxisSettings.defaultsFor(Axis.YAW);

	@Test
	void defaultsMapEachAxisToItselfExceptRollWhichIsOff() {
		assertEquals(new AxisSettings(AxisSource.YAW, 1.0, false, -180, 180), AxisSettings.defaultsFor(Axis.YAW));
		assertEquals(new AxisSettings(AxisSource.PITCH, 1.0, false, -90, 90), AxisSettings.defaultsFor(Axis.PITCH));
		assertEquals(new AxisSettings(AxisSource.NONE, 1.0, false, -180, 180), AxisSettings.defaultsFor(Axis.ROLL));
	}

	@Test
	void defaultsAreValid() {
		for (Axis axis : Axis.values()) {
			AxisSettings defaults = AxisSettings.defaultsFor(axis);

			AxisSettings.Validated result = defaults.validate(axis);

			assertEquals(defaults, result.settings());
			assertTrue(result.warnings().isEmpty(), axis.name());
		}
	}

	@Test
	void fullRangeMeansUnlimitedForYawOnly() {
		assertTrue(YAW.isUnlimited(Axis.YAW));
		assertFalse(YAW.withLimits(-180, 179).isUnlimited(Axis.YAW));
		assertFalse(YAW.withLimits(-179, 180).isUnlimited(Axis.YAW));
		assertFalse(AxisSettings.defaultsFor(Axis.PITCH).isUnlimited(Axis.PITCH));
		assertFalse(AxisSettings.defaultsFor(Axis.ROLL).isUnlimited(Axis.ROLL));
	}

	@Test
	void pitchAndRollAreAlwaysKeptWithinTheirRange() {
		// A scaled axis, or one driven by the unwrapped yaw, could otherwise exceed the range.
		assertEquals(90, AxisSettings.defaultsFor(Axis.PITCH).clamp(Axis.PITCH, 400));
		assertEquals(-90, AxisSettings.defaultsFor(Axis.PITCH).clamp(Axis.PITCH, -400));
		assertEquals(180, AxisSettings.defaultsFor(Axis.ROLL).clamp(Axis.ROLL, 400));
	}

	@Test
	void clampRespectsLimitsUnlessUnlimited() {
		AxisSettings limited = YAW.withLimits(-30, 60);

		assertEquals(60, limited.clamp(Axis.YAW, 90));
		assertEquals(-30, limited.clamp(Axis.YAW, -90));
		assertEquals(10, limited.clamp(Axis.YAW, 10));
		assertEquals(400, YAW.clamp(Axis.YAW, 400));
	}

	@Test
	void missingSourceFallsBackToDefault() {
		AxisSettings.Validated result = new AxisSettings(null, 1, false, -180, 180).validate(Axis.YAW);

		assertEquals(AxisSource.YAW, result.settings().source());
		assertEquals(1, result.warnings().size());
		assertTrue(result.warnings().get(0).startsWith("yaw"));
	}

	@Test
	void scaleOutsideRangeFallsBack() {
		assertFixed(YAW.withScale(Double.NaN), Axis.YAW, YAW);
		assertFixed(YAW.withScale(10.001), Axis.YAW, YAW);
		assertFixed(YAW.withScale(-0.001), Axis.YAW, YAW);
		assertEquals(10, YAW.withScale(10).validate(Axis.YAW).settings().scale());
		assertTrue(YAW.withScale(0).validate(Axis.YAW).warnings().isEmpty());
	}

	@Test
	void limitsMustStayWithinTheAxisRangeAndContainCentre() {
		assertFixed(YAW.withLimits(-181, 180), Axis.YAW, YAW);
		assertFixed(YAW.withLimits(-180, 181), Axis.YAW, YAW);
		assertFixed(YAW.withLimits(5, 90), Axis.YAW, YAW);
		assertFixed(YAW.withLimits(-90, -5), Axis.YAW, YAW);
		assertFixed(YAW.withLimits(Double.NaN, 90), Axis.YAW, YAW);
		assertFixed(YAW.withLimits(-90, Double.NaN), Axis.YAW, YAW);
		assertTrue(YAW.withLimits(0, 0).validate(Axis.YAW).warnings().isEmpty());
	}

	@Test
	void pitchRangeIsNarrower() {
		AxisSettings pitch = AxisSettings.defaultsFor(Axis.PITCH);

		assertFixed(pitch.withLimits(-91, 90), Axis.PITCH, pitch);
		assertFixed(pitch.withLimits(-90, 91), Axis.PITCH, pitch);
		assertTrue(pitch.withLimits(-90, 0).validate(Axis.PITCH).warnings().isEmpty());
	}

	@Test
	void validLimitsAndScaleAreKept() {
		AxisSettings custom = new AxisSettings(AxisSource.ROLL, 2.5, true, -45, 10);

		AxisSettings.Validated result = custom.validate(Axis.YAW);

		assertEquals(custom, result.settings());
		assertTrue(result.warnings().isEmpty());
	}

	@Test
	void withersReturnNewInstances() {
		AxisSettings changed = YAW.withSource(AxisSource.ROLL).withInvert(true).withScale(2).withLimits(-10, 10);

		assertEquals(new AxisSettings(AxisSource.ROLL, 2, true, -10, 10), changed);
		assertEquals(AxisSettings.defaultsFor(Axis.YAW), YAW);
	}

	private static void assertFixed(AxisSettings bad, Axis axis, AxisSettings expected) {
		AxisSettings.Validated result = bad.validate(axis);

		assertEquals(expected, result.settings(), bad.toString());
		assertEquals(1, result.warnings().size(), bad.toString());
		assertTrue(result.warnings().get(0).startsWith(axis.label()), result.warnings().get(0));
	}
}
