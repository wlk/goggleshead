package dev.langiewicz.goggleshead.e2e;

import dev.langiewicz.goggleshead.core.HeadPose;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.OpentrackPacket;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stands in for a head tracker: streams opentrack UDP packets to 127.0.0.1 at 100 Hz (the rate DJI
 * Goggles 3 with shramko-goggles-link report head pose at).
 */
public final class FakeTracker implements AutoCloseable {

	private static final long PERIOD_MILLIS = 10;
	/** Where real trackers send (IPv4 loopback); getLoopbackAddress() may be ::1 when IPv6 is preferred. */
	private static final InetAddress TARGET = InetAddress.ofLiteral(HeadTrackingConfig.DEFAULT_BIND_ADDRESS);

	private final AtomicReference<HeadPose> pose = new AtomicReference<>(new HeadPose(0, 0, 0, 0, 0, 0));
	private final DatagramSocket socket;
	private final ScheduledExecutorService sender;
	private final int port;
	private ScheduledFuture<?> task;

	private FakeTracker(DatagramSocket socket, int port) {
		this.socket = socket;
		this.port = port;
		this.sender = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, "fake-tracker");
			thread.setDaemon(true);
			return thread;
		});
	}

	public static FakeTracker start(int port) {
		try {
			FakeTracker tracker = new FakeTracker(new DatagramSocket(), port);
			tracker.task = tracker.sender.scheduleAtFixedRate(
					tracker::sendCurrent, 0, PERIOD_MILLIS, TimeUnit.MILLISECONDS);
			return tracker;
		} catch (SocketException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Sets the head orientation in opentrack's convention (yaw right, pitch up, roll right). */
	public void look(double yaw, double pitch, double roll) {
		pose.set(new HeadPose(0, 0, 0, yaw, pitch, roll));
	}

	private void sendCurrent() {
		byte[] data = OpentrackPacket.encode(pose.get());
		try {
			socket.send(new DatagramPacket(data, data.length, TARGET, port));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Stops sending; fails if sending stopped early, with the UDP error that stopped it as the cause. */
	@Override
	public void close() {
		// A periodic task only ends on its own by throwing; the executor keeps that exception in the future.
		boolean failed = task.state() == Future.State.FAILED;
		task.cancel(true);
		sender.shutdownNow();
		socket.close();
		if (failed) {
			throw new IllegalStateException("fake tracker stopped sending early", task.exceptionNow());
		}
	}
}
