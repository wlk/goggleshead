package dev.langiewicz.goggleshead.core;

import java.util.Objects;

/** Health of the UDP listener, with a human-readable detail (address or error message). */
public record ReceiverStatus(State state, String detail) {

	/** Listener lifecycle. */
	public enum State {
		LISTENING,
		FAILED,
		STOPPED
	}

	public ReceiverStatus {
		Objects.requireNonNull(state, "state");
		Objects.requireNonNull(detail, "detail");
	}

	public static ReceiverStatus listening(String address) {
		return new ReceiverStatus(State.LISTENING, address);
	}

	public static ReceiverStatus failed(String reason) {
		return new ReceiverStatus(State.FAILED, reason);
	}

	public static ReceiverStatus stopped() {
		return new ReceiverStatus(State.STOPPED, "stopped");
	}
}
