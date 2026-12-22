package dev.langiewicz.goggleshead.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Listens for opentrack UDP packets on a daemon thread and keeps only the newest pose.
 *
 * <p>Construction never throws: a bind failure (typically opentrack already owning port 4242)
 * is reported through {@link #status()} so the game can tell the player what is wrong.
 */
public final class UdpPoseReceiver implements AutoCloseable {

	private static final Logger LOG = LoggerFactory.getLogger("goggleshead/udp");
	private static final int RECEIVE_BUFFER = 512;
	private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(1);

	private final AtomicReference<TimedPose> latest = new AtomicReference<>();
	private final AtomicReference<ReceiverStatus> status;
	private final AtomicLong accepted = new AtomicLong();
	private final AtomicLong rejected = new AtomicLong();
	private final LongSupplier clock;
	/** Null when binding failed; then there is no listener thread either. */
	private final DatagramSocket socket;
	private final Thread listener;

	private UdpPoseReceiver(DatagramSocket socket, ReceiverStatus initial, LongSupplier clock) {
		this.socket = socket;
		this.status = new AtomicReference<>(initial);
		this.clock = clock;
		this.listener = socket == null ? null : listenerThread(socket.getLocalPort());
	}

	private Thread listenerThread(int port) {
		Thread thread = new Thread(this::receiveLoop, "goggleshead-udp-" + port);
		thread.setDaemon(true);
		return thread;
	}

	/**
	 * Binds {@code host:port} and starts receiving.
	 *
	 * @param clock monotonic nanosecond clock used to timestamp poses
	 */
	@SuppressWarnings("PMD.CloseResource") // the socket is owned by the returned receiver and closed in close()
	public static UdpPoseReceiver start(String host, int port, LongSupplier clock) {
		String address = host + ":" + port;
		Optional<InetAddress> bindAddress = IpLiteral.parse(host);
		if (bindAddress.isEmpty()) {
			LOG.error("Head tracking disabled: bind address {} is not an IP address", host);
			ReceiverStatus failure = ReceiverStatus.failed("bind address is not an IP address: " + host);
			return new UdpPoseReceiver(null, failure, clock);
		}
		DatagramSocket socket;
		try {
			socket = new DatagramSocket(new InetSocketAddress(bindAddress.get(), port));
		} catch (SocketException | IllegalArgumentException e) {
			LOG.error("Head tracking disabled: cannot listen on UDP {} ({}). Is opentrack running?", address,
					e.getMessage());
			return new UdpPoseReceiver(null,
					ReceiverStatus.failed("cannot listen on UDP " + address + ": " + e.getMessage()), clock);
		}
		String bound = host + ":" + socket.getLocalPort();
		UdpPoseReceiver receiver = new UdpPoseReceiver(socket, ReceiverStatus.listening(bound), clock);
		receiver.listener.start();
		LOG.info("Listening for goggles head tracking on UDP {}", bound);
		return receiver;
	}

	public Optional<TimedPose> latest() {
		return Optional.ofNullable(latest.get());
	}

	public ReceiverStatus status() {
		return status.get();
	}

	/** Local port actually bound (useful when started with port 0), or -1 if binding failed. */
	public int boundPort() {
		return socket == null ? -1 : socket.getLocalPort();
	}

	public long acceptedPackets() {
		return accepted.get();
	}

	public long rejectedPackets() {
		return rejected.get();
	}

	/** Stops listening; when this returns, the port is free to bind again. */
	@Override
	public void close() {
		status.set(ReceiverStatus.stopped());
		if (socket != null) {
			socket.close();
			awaitListenerExit();
		}
	}

	/**
	 * On Linux a thread blocked in {@code receive()} keeps the socket, and so the port, alive until
	 * it wakes up after {@code close()}; waiting for it makes closing synchronous on every OS.
	 */
	private void awaitListenerExit() {
		try {
			if (!listener.join(CLOSE_TIMEOUT)) {
				LOG.warn("UDP listener {} did not stop within {} ms", listener.getName(), CLOSE_TIMEOUT.toMillis());
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void receiveLoop() {
		byte[] buffer = new byte[RECEIVE_BUFFER];
		DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
		while (!socket.isClosed()) {
			try {
				socket.receive(packet);
			} catch (IOException e) {
				if (!socket.isClosed()) {
					LOG.error("Head tracking UDP receive failed", e);
					status.set(ReceiverStatus.failed("receive failed: " + e.getMessage()));
				}
				return;
			}
			handle(packet);
		}
	}

	private void handle(DatagramPacket packet) {
		Optional<HeadPose> pose = OpentrackPacket.parse(packet.getData(), packet.getOffset(), packet.getLength());
		if (pose.isPresent()) {
			latest.set(new TimedPose(pose.get(), clock.getAsLong()));
			accepted.incrementAndGet();
		} else if (rejected.incrementAndGet() == 1) {
			LOG.warn("Ignoring malformed head tracking packet from {} ({} bytes, expected {})",
					packet.getSocketAddress(), packet.getLength(), OpentrackPacket.SIZE);
		}
	}
}
