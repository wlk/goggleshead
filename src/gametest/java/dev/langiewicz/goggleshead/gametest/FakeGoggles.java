package dev.langiewicz.goggleshead.gametest;

import dev.langiewicz.goggleshead.core.HeadPose;
import dev.langiewicz.goggleshead.core.OpentrackPacket;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stands in for shramko-goggles-link: streams opentrack packets to 127.0.0.1 at 100 Hz, the rate
 * the DJI Goggles 3 report head pose at.
 */
final class FakeGoggles implements AutoCloseable {

	private static final long PERIOD_MILLIS = 10;

	private final AtomicReference<HeadPose> pose = new AtomicReference<>(new HeadPose(0, 0, 0, 0, 0, 0));
	private final DatagramSocket socket;
	private final ScheduledExecutorService sender;
	private final int port;
	private ScheduledFuture<?> task;

	private FakeGoggles(DatagramSocket socket, int port) {
		this.socket = socket;
		this.port = port;
		this.sender = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, "fake-goggles");
			thread.setDaemon(true);
			return thread;
		});
	}

	static FakeGoggles start(int port) {
		try {
			FakeGoggles goggles = new FakeGoggles(new DatagramSocket(), port);
			goggles.task = goggles.sender.scheduleAtFixedRate(
					goggles::sendCurrent, 0, PERIOD_MILLIS, TimeUnit.MILLISECONDS);
			return goggles;
		} catch (SocketException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Sets the head orientation in the goggles' convention (yaw right, pitch up, roll right). */
	void look(double yaw, double pitch, double roll) {
		pose.set(new HeadPose(0, 0, 0, yaw, pitch, roll));
	}

	private void sendCurrent() {
		byte[] data = OpentrackPacket.encode(pose.get());
		try {
			socket.send(new DatagramPacket(data, data.length, InetAddress.getLoopbackAddress(), port));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void close() {
		boolean failed = task.isDone() && !task.isCancelled();
		task.cancel(true);
		sender.shutdownNow();
		socket.close();
		if (failed) {
			throw new IllegalStateException("fake goggles stopped sending early; see the log for the UDP error");
		}
	}
}
