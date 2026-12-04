package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.AngleMath;
import dev.langiewicz.goggleshead.core.HeadOffset;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.PitchLimiter;
import dev.langiewicz.goggleshead.core.PoseProcessor;
import dev.langiewicz.goggleshead.core.TrackerState;
import dev.langiewicz.goggleshead.core.TrackingMode;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import dev.langiewicz.goggleshead.core.UdpPoseReceiver;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Glue between the pose pipeline and Minecraft. Every method is called on the client (render)
 * thread; the only cross-thread data is the receiver's newest pose, which {@link UdpPoseReceiver}
 * publishes atomically. Fields are volatile so a misuse from another thread still sees whole values.
 */
public final class HeadTrackingController {

	/** {@code Entity.turn} multiplies its arguments by this (a float in vanilla) before adding them. */
	private static final float ENTITY_TURN_DEGREES_PER_UNIT = 0.15F;
	private static final long NANOS_PER_MILLI = 1_000_000L;

	private final ReceiverFactory receivers;
	private final LongSupplier clock;
	private volatile UdpPoseReceiver receiver;
	private volatile HeadTrackingConfig config;
	private volatile TrackerState state = TrackerState.initial();
	/** Head pitch beyond Minecraft's +-90 limit that is still owed to the player (see PitchLimiter). */
	private volatile double pitchExcess;

	public HeadTrackingController(HeadTrackingConfig config, ReceiverFactory receivers, LongSupplier clock) {
		this.config = config;
		this.receivers = receivers;
		this.clock = clock;
		this.receiver = receivers.start(config.bindAddress(), config.port());
	}

	/** Called once per rendered frame, right after vanilla applied mouse movement. */
	public void onFrame(Minecraft minecraft) {
		HeadTrackingConfig current = config;
		TrackerState previous = state;
		TrackerState next = PoseProcessor.step(previous, receiver.latest(), clock.getAsLong(), current);
		state = next;
		if (!next.continuous()) {
			pitchExcess = 0;
		}
		LocalPlayer player = minecraft.player;
		if (current.mode() != TrackingMode.PLAYER || player == null || !isPlaying(minecraft)) {
			return;
		}
		HeadOffset delta = PoseProcessor.turnDelta(previous, next);
		if (!delta.isZero()) {
			turnPlayer(player, delta);
		}
	}

	private void turnPlayer(LocalPlayer player, HeadOffset delta) {
		PitchLimiter.Result pitch = PitchLimiter.apply(player.getXRot(), pitchExcess, delta.pitch());
		pitchExcess = pitch.excess();
		player.turn(delta.yaw() / ENTITY_TURN_DEGREES_PER_UNIT, pitch.appliedDelta() / ENTITY_TURN_DEGREES_PER_UNIT);
	}

	/** Extra rotation for the first-person camera on top of the player's own rotation. */
	public HeadOffset cameraOffset() {
		TrackerState current = state;
		if (!current.active()) {
			return HeadOffset.ZERO;
		}
		HeadOffset offset = current.offset();
		return config.mode() == TrackingMode.CAMERA
				// Yaw is unwrapped (a swivel chair can add full turns); the camera only needs the angle.
				? new HeadOffset(AngleMath.wrapDegrees(offset.yaw()), offset.pitch(), offset.roll())
				: new HeadOffset(0, 0, offset.roll());
	}

	public void recentre() {
		state = PoseProcessor.recentre(state);
	}

	/**
	 * Applies a saved config. The UDP listener is restarted when its address or port changed, and
	 * the view is recentred when anything but the on/off switch changed (the mapping may differ).
	 *
	 * @return true if the UDP listener was restarted
	 */
	public boolean applyConfig(HeadTrackingConfig updated) {
		HeadTrackingConfig previous = config;
		config = updated;
		if (!previous.withEnabled(updated.enabled()).equals(updated)) {
			state = PoseProcessor.recentre(state);
		}
		if (previous.sameListener(updated)) {
			return false;
		}
		receiver.close();
		receiver = receivers.start(updated.bindAddress(), updated.port());
		return true;
	}

	public TrackingStatus status() {
		HeadTrackingConfig current = config;
		long now = clock.getAsLong();
		boolean fresh = receiver.latest()
				.map(pose -> now - pose.receivedAtNanos() <= current.timeoutMs() * NANOS_PER_MILLI)
				.orElse(false);
		return TrackingStatus.of(current.enabled(), receiver.status(), fresh);
	}

	public HeadTrackingConfig config() {
		return config;
	}

	public UdpPoseReceiver receiver() {
		return receiver;
	}

	/** Stops the UDP listener. */
	public void stop() {
		receiver.close();
	}

	private static boolean isPlaying(Minecraft minecraft) {
		return minecraft.gui.screen() == null && !minecraft.isPaused();
	}
}
