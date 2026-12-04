package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.AngleMath;
import dev.langiewicz.goggleshead.core.HeadOffset;
import dev.langiewicz.goggleshead.core.HeadTrackingConfig;
import dev.langiewicz.goggleshead.core.PitchLimiter;
import dev.langiewicz.goggleshead.core.PoseProcessor;
import dev.langiewicz.goggleshead.core.ReceiverStatus;
import dev.langiewicz.goggleshead.core.TrackerState;
import dev.langiewicz.goggleshead.core.TrackingMode;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import dev.langiewicz.goggleshead.core.UdpPoseReceiver;
import java.util.Optional;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Glue between the pose pipeline and Minecraft. Every method is called on the client (render)
 * thread; the only cross-thread data is the receiver's newest pose, which {@link UdpPoseReceiver}
 * publishes atomically. Fields are volatile so a misuse from another thread still sees whole values.
 *
 * <p>While the mod is switched off ({@link HeadTrackingConfig#modEnabled()}) there is no UDP
 * listener and every hook returns without touching the game.
 */
// The controller owns the listener and closes it in switchOff(); locals are snapshots of the volatile field.
@SuppressWarnings("PMD.CloseResource")
public final class HeadTrackingController {

	/** {@code Entity.turn} multiplies its arguments by this (a float in vanilla) before adding them. */
	private static final float ENTITY_TURN_DEGREES_PER_UNIT = 0.15F;
	private static final long NANOS_PER_MILLI = 1_000_000L;

	private final ReceiverFactory receivers;
	private final LongSupplier clock;
	/** Null while the mod is switched off. */
	private volatile UdpPoseReceiver receiver;
	private volatile HeadTrackingConfig config;
	private volatile TrackerState state = TrackerState.initial();
	/** Head pitch beyond Minecraft's +-90 limit that is still owed to the player (see PitchLimiter). */
	private volatile double pitchExcess;

	public HeadTrackingController(HeadTrackingConfig config, ReceiverFactory receivers, LongSupplier clock) {
		this.config = config;
		this.receivers = receivers;
		this.clock = clock;
		this.receiver = config.modEnabled() ? receivers.start(config.bindAddress(), config.port()) : null;
	}

	/** False while the mod is switched off. */
	public boolean isActive() {
		return receiver != null;
	}

	/** Called once per rendered frame, right after vanilla applied mouse movement. */
	public void onFrame(Minecraft minecraft) {
		UdpPoseReceiver listener = receiver;
		if (listener == null) {
			return; // switched off: leave the game alone
		}
		HeadTrackingConfig current = config;
		TrackerState previous = state;
		TrackerState next = PoseProcessor.step(previous, listener.latest(), clock.getAsLong(), current);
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
		if (receiver == null || !current.active()) {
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
	 * Applies a saved config. Switching the mod off closes the UDP listener; switching it on,
	 * changing the address or port, or saving while the listener is not listening (typically
	 * opentrack held the port and has been closed since) (re)starts it. Flipping only the tracking
	 * on/off switch (the H key) never restarts it, so each press does not rebind a taken port. The
	 * view is recentred when anything but that switch changed (the mapping may differ).
	 *
	 * @return true if the UDP listener was started, restarted or closed
	 */
	public boolean applyConfig(HeadTrackingConfig updated) {
		HeadTrackingConfig previous = config;
		config = updated;
		if (!updated.modEnabled()) {
			return switchOff();
		}
		if (!previous.withEnabled(updated.enabled()).equals(updated)) {
			state = PoseProcessor.recentre(state);
		}
		UdpPoseReceiver current = receiver;
		if (current != null && previous.sameListener(updated)
				&& (isListening(current) || onlyTrackingToggled(previous, updated))) {
			return false;
		}
		if (current != null) {
			current.close();
		}
		receiver = receivers.start(updated.bindAddress(), updated.port());
		return true;
	}

	/** Closes the listener and forgets the head pose; returns false if it was already off. */
	private boolean switchOff() {
		UdpPoseReceiver current = receiver;
		if (current == null) {
			return false;
		}
		receiver = null;
		current.close();
		state = TrackerState.initial();
		pitchExcess = 0;
		return true;
	}

	public TrackingStatus status() {
		UdpPoseReceiver listener = receiver;
		if (listener == null) {
			return TrackingStatus.MOD_OFF;
		}
		HeadTrackingConfig current = config;
		long now = clock.getAsLong();
		boolean fresh = listener.latest()
				.map(pose -> now - pose.receivedAtNanos() <= current.timeoutMs() * NANOS_PER_MILLI)
				.orElse(false);
		return TrackingStatus.of(current.enabled(), listener.status(), fresh);
	}

	public HeadTrackingConfig config() {
		return config;
	}

	/** The UDP listener; empty while the mod is switched off. */
	public Optional<UdpPoseReceiver> receiver() {
		return Optional.ofNullable(receiver);
	}

	/** Stops the UDP listener. */
	public void stop() {
		switchOff();
	}

	private static boolean isListening(UdpPoseReceiver listener) {
		return listener.status().state() == ReceiverStatus.State.LISTENING;
	}

	/** True when the tracking on/off switch flipped and nothing else changed. */
	private static boolean onlyTrackingToggled(HeadTrackingConfig previous, HeadTrackingConfig updated) {
		return previous.enabled() != updated.enabled() && previous.withEnabled(updated.enabled()).equals(updated);
	}

	private static boolean isPlaying(Minecraft minecraft) {
		return minecraft.gui.screen() == null && !minecraft.isPaused();
	}
}
