package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
	void onlyYawWithTheFullRangeIsUnlimited() {
		// Unwrapped yaw exceeds one turn on a swivel chair, and any axis can be driven by it.
		HeadOffset right = new HeadOffset(400, 0, 0);
		HeadOffset left = new HeadOffset(-400, 0, 0);
		AxisSettings pitch = AxisSettings.defaultsFor(Axis.PITCH).withSource(AxisSource.YAW);
		AxisSettings roll = AxisSettings.defaultsFor(Axis.ROLL).withSource(AxisSource.YAW);

		assertEquals(400, YAW.map(Axis.YAW, right));
		assertEquals(179, YAW.withLimits(-180, 179).map(Axis.YAW, right));
		assertEquals(-179, YAW.withLimits(-179, 180).map(Axis.YAW, left));
		assertEquals(90, pitch.map(Axis.PITCH, right));
		assertEquals(-90, pitch.map(Axis.PITCH, left));
		assertEquals(180, roll.map(Axis.ROLL, right));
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

	private static void assertFixed(AxisSettings bad, Axis axis, AxisSettings expected) {
		AxisSettings.Validated result = bad.validate(axis);

		assertEquals(expected, result.settings(), bad.toString());
		assertEquals(1, result.warnings().size(), bad.toString());
		assertTrue(result.warnings().get(0).startsWith(axis.label()), result.warnings().get(0));
	}
}
