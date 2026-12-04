package dev.langiewicz.goggleshead.core;

/** What the player is told when they press a head-tracking key. */
public enum TrackingStatus {
	/** The whole mod is switched off in its settings; {@link #of} never returns it. */
	MOD_OFF,
	/** Head tracking is paused (the toggle key or the "Head tracking enabled" setting). */
	OFF,
	RECEIVER_FAILED,
	WAITING_FOR_DATA,
	TRACKING;

	public static TrackingStatus of(boolean enabled, ReceiverStatus receiver, boolean receivingFreshPoses) {
		if (!enabled) {
			return OFF;
		}
		if (receiver.state() != ReceiverStatus.State.LISTENING) {
			return RECEIVER_FAILED;
		}
		return receivingFreshPoses ? TRACKING : WAITING_FOR_DATA;
	}
}
