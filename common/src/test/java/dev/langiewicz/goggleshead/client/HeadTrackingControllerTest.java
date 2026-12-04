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
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HeadTrackingControllerTest {

	private static final HeadTrackingConfig ON = HeadTrackingConfig.defaults();
	private static final HeadTrackingConfig OFF = ON.withModEnabled(false);
	private static final int ANY_FREE_PORT = 0;
	private static final InetAddress LOOPBACK = InetAddress.ofLiteral(HeadTrackingConfig.DEFAULT_BIND_ADDRESS);

	/** Records every listener the controller opens; each one binds a free loopback port. */
	private final List<UdpPoseReceiver> started = new ArrayList<>();
	private final ReceiverFactory receivers = (address, port) -> {
		UdpPoseReceiver receiver = UdpPoseReceiver.start(address, ANY_FREE_PORT, System::nanoTime);
		started.add(receiver);
		return receiver;
	};

	/** Like {@link #receivers} but binds the configured port, so a test can occupy it first. */
	private final ReceiverFactory receiversOnTheConfiguredPort = (address, port) -> {
		UdpPoseReceiver receiver = UdpPoseReceiver.start(address, port, System::nanoTime);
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
		assertEquals(TrackingStatus.MOD_OFF, controller.status());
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
	void savingTheSameSettingsRetriesAListenerThatCouldNotBind() throws IOException {
		HeadTrackingConfig config;
		HeadTrackingController controller;
		try (DatagramSocket opentrack = new DatagramSocket(new InetSocketAddress(LOOPBACK, ANY_FREE_PORT))) {
			config = ON.toBuilder().port(opentrack.getLocalPort()).build();
			controller = new HeadTrackingController(config, receiversOnTheConfiguredPort, System::nanoTime);
			assertEquals(ReceiverStatus.State.FAILED, controller.receiver().orElseThrow().status().state());
		}
		// The player closed opentrack and saves the settings (or reloads them) without changing them.

		boolean changed = controller.applyConfig(config);

		assertTrue(changed);
		assertEquals(2, started.size());
		assertEquals(ReceiverStatus.State.LISTENING, controller.receiver().orElseThrow().status().state());
	}

	@Test
	void togglingTrackingDoesNotRetryAListenerThatCouldNotBind() throws IOException {
		try (DatagramSocket opentrack = new DatagramSocket(new InetSocketAddress(LOOPBACK, ANY_FREE_PORT))) {
			HeadTrackingConfig config = ON.toBuilder().port(opentrack.getLocalPort()).build();
			HeadTrackingController controller =
					new HeadTrackingController(config, receiversOnTheConfiguredPort, System::nanoTime);

			// The tracking key (H) saves the same settings with tracking flipped; it must not rebind each time.
			boolean changed = controller.applyConfig(config.withEnabled(!config.enabled()));

			assertFalse(changed);
			assertEquals(1, started.size());
			assertEquals(ReceiverStatus.State.FAILED, controller.receiver().orElseThrow().status().state());
		}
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
