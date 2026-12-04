package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import org.junit.jupiter.api.Test;

/** Integration tests: real UDP sockets on the loopback interface, like shramko-goggles-link uses. */
class UdpPoseReceiverTest {

	private static final long WAIT_NANOS = 3_000_000_000L;
	private static final long SLOW_HANDLING_MILLIS = 300;

	@Test
	void receivesPosesSentLikeOpentrackForwarder() throws Exception {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, System::nanoTime)) {
			assertEquals(ReceiverStatus.State.LISTENING, receiver.status().state());

			send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, 12.5, -3.25, 1.0)));

			waitUntil(() -> receiver.latest().isPresent());
			TimedPose latest = receiver.latest().orElseThrow();
			assertEquals(12.5, latest.pose().yaw());
			assertEquals(-3.25, latest.pose().pitch());
			assertEquals(1.0, latest.pose().roll());
			assertEquals(1, receiver.acceptedPackets());
		}
	}

	@Test
	void keepsOnlyTheNewestPose() throws Exception {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, System::nanoTime)) {
			for (int i = 1; i <= 5; i++) {
				send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, i, 0, 0)));
			}

			waitUntil(() -> receiver.acceptedPackets() == 5);
			assertEquals(5.0, receiver.latest().orElseThrow().pose().yaw());
		}
	}

	@Test
	void malformedPacketsAreCountedAndIgnored() throws Exception {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, System::nanoTime)) {
			send(receiver.boundPort(), new byte[] {1, 2, 3});
			send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, Double.NaN, 0, 0)));
			send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, 7, 0, 0)));

			waitUntil(() -> receiver.acceptedPackets() == 1 && receiver.rejectedPackets() == 2);
			assertEquals(7.0, receiver.latest().orElseThrow().pose().yaw());
		}
	}

	@Test
	void timestampsComeFromTheInjectedClock() throws Exception {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, () -> 42L)) {
			send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, 1, 0, 0)));

			waitUntil(() -> receiver.latest().isPresent());
			assertEquals(42L, receiver.latest().orElseThrow().receivedAtNanos());
		}
	}

	@Test
	void portInUseReportsFailureInsteadOfThrowing() throws Exception {
		try (DatagramSocket occupier = new DatagramSocket(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
				UdpPoseReceiver receiver =
						UdpPoseReceiver.start("127.0.0.1", occupier.getLocalPort(), System::nanoTime)) {
			assertEquals(ReceiverStatus.State.FAILED, receiver.status().state());
			assertTrue(receiver.status().detail().contains(String.valueOf(occupier.getLocalPort())));
			assertEquals(Optional.empty(), receiver.latest());
		}
	}

	@Test
	void unknownHostReportsFailure() {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("no-such-host.invalid", 4242, System::nanoTime)) {
			assertEquals(ReceiverStatus.State.FAILED, receiver.status().state());
		}
	}

	@Test
	void outOfRangePortReportsFailureInsteadOfThrowing() {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 70_000, System::nanoTime)) {
			assertEquals(ReceiverStatus.State.FAILED, receiver.status().state());
			assertTrue(receiver.status().detail().contains("70000"), receiver.status().detail());
		}
	}

	@Test
	void listenerThreadIsDaemonSoItNeverKeepsTheGameAlive() {
		try (UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, System::nanoTime)) {
			String name = "goggleshead-udp-" + receiver.boundPort();

			Thread listener = Thread.getAllStackTraces().keySet().stream()
					.filter(thread -> thread.getName().equals(name))
					.findFirst()
					.orElseThrow();

			assertTrue(listener.isDaemon());
		}
	}

	@Test
	void closeStopsListening() throws Exception {
		UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, System::nanoTime);
		int port = receiver.boundPort();

		receiver.close();

		assertEquals(ReceiverStatus.State.STOPPED, receiver.status().state());
		InetSocketAddress sameAddress = new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
		try (DatagramSocket rebound = new DatagramSocket(sameAddress)) {
			assertEquals(port, rebound.getLocalPort());
		}
		receiver.close(); // idempotent
	}

	@Test
	void closeReturnsOnlyAfterTheListenerThreadEnded() throws Exception {
		CountDownLatch handlingPacket = new CountDownLatch(1);
		LongSupplier slowClock = () -> { // called while a packet is handled: keeps the listener busy
			handlingPacket.countDown();
			pause(SLOW_HANDLING_MILLIS);
			return System.nanoTime();
		};
		UdpPoseReceiver receiver = UdpPoseReceiver.start("127.0.0.1", 0, slowClock);
		String name = "goggleshead-udp-" + receiver.boundPort();
		send(receiver.boundPort(), OpentrackPacket.encode(new HeadPose(0, 0, 0, 1, 0, 0)));
		assertTrue(handlingPacket.await(WAIT_NANOS, TimeUnit.NANOSECONDS));

		receiver.close();

		boolean running = Thread.getAllStackTraces().keySet().stream()
				.anyMatch(thread -> thread.getName().equals(name) && thread.isAlive());
		assertFalse(running, "listener thread still running after close(), so its port may still be bound");
	}

	private static void pause(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void send(int port, byte[] payload) throws IOException {
		try (DatagramSocket socket = new DatagramSocket()) {
			socket.send(new DatagramPacket(payload, payload.length, InetAddress.getLoopbackAddress(), port));
		}
	}

	private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
		long deadline = System.nanoTime() + WAIT_NANOS;
		while (!condition.getAsBoolean()) {
			if (System.nanoTime() > deadline) {
				throw new AssertionError("condition not met within 3 s");
			}
			Thread.sleep(5);
		}
	}
}
