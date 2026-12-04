package dev.langiewicz.goggleshead.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.langiewicz.goggleshead.core.HeadOffset;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.ReceiverStatus;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import dev.langiewicz.goggleshead.core.UdpPoseReceiver;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HeadTrackingControllerTest {

	private static final HeadTrackingConfig ON = HeadTrackingConfig.defaults();
	private static final HeadTrackingConfig OFF = ON.withModEnabled(false);
	private static final int ANY_FREE_PORT = 0;

	/** Records every listener the controller opens; each one binds a free loopback port. */
	private final List<UdpPoseReceiver> started = new ArrayList<>();
	private final ReceiverFactory receivers = (address, port) -> {
		UdpPoseReceiver receiver = UdpPoseReceiver.start(address, ANY_FREE_PORT, System::nanoTime);
		started.add(receiver);
		return receiver;
	};

	@AfterEach
	void closeListeners() {
		started.forEach(UdpPoseReceiver::close);
	}

	@Test
	void switchedOffModOpensNoListener() {
		HeadTrackingController controller = new HeadTrackingController(OFF, receivers, System::nanoTime);

		assertTrue(started.isEmpty());
		assertFalse(controller.isActive());
		assertTrue(controller.receiver().isEmpty());
		assertEquals(TrackingStatus.OFF, controller.status());
	}

	@Test
	void switchedOffModLeavesTheGameAlone() {
		HeadTrackingController controller = new HeadTrackingController(OFF, receivers, System::nanoTime);

		assertDoesNotThrow(() -> controller.onFrame(null)); // must not even look at the game
		assertEquals(HeadOffset.ZERO, controller.cameraOffset());
	}

	@Test
	void switchingTheModOffClosesTheListener() {
		HeadTrackingController controller = new HeadTrackingController(ON, receivers, System::nanoTime);

		boolean changed = controller.applyConfig(OFF);

		assertTrue(changed);
		assertEquals(1, started.size());
		assertEquals(ReceiverStatus.State.STOPPED, started.getFirst().status().state());
		assertFalse(controller.isActive());
		assertTrue(controller.receiver().isEmpty());
	}

	@Test
	void switchingTheModBackOnOpensANewListener() {
		HeadTrackingController controller = new HeadTrackingController(OFF, receivers, System::nanoTime);

		boolean changed = controller.applyConfig(ON);

		assertTrue(changed);
		assertEquals(1, started.size());
		assertTrue(controller.isActive());
		assertEquals(ReceiverStatus.State.LISTENING, controller.receiver().orElseThrow().status().state());
	}

	@Test
	void changingOtherSettingsWhileSwitchedOffOpensNothing() {
		HeadTrackingController controller = new HeadTrackingController(OFF, receivers, System::nanoTime);

		boolean changed = controller.applyConfig(OFF.toBuilder().port(5555).build());

		assertFalse(changed);
		assertTrue(started.isEmpty());
	}

	@Test
	void unchangedListenerIsKept() {
		HeadTrackingController controller = new HeadTrackingController(ON, receivers, System::nanoTime);

		boolean changed = controller.applyConfig(ON.withEnabled(false));

		assertFalse(changed);
		assertEquals(1, started.size());
		assertTrue(controller.isActive());
	}
}
