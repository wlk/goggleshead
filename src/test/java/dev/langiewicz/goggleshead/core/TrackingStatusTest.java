package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TrackingStatusTest {

	private static final ReceiverStatus LISTENING = ReceiverStatus.listening("127.0.0.1:4242");
	private static final ReceiverStatus FAILED = ReceiverStatus.failed("Address already in use");

	@Test
	void disabledWinsOverEverything() {
		assertEquals(TrackingStatus.OFF, TrackingStatus.of(false, FAILED, true));
		assertEquals(TrackingStatus.OFF, TrackingStatus.of(false, LISTENING, true));
	}

	@Test
	void receiverFailureIsReported() {
		assertEquals(TrackingStatus.RECEIVER_FAILED, TrackingStatus.of(true, FAILED, false));
		assertEquals(TrackingStatus.RECEIVER_FAILED, TrackingStatus.of(true, ReceiverStatus.stopped(), false));
	}

	@Test
	void listeningWithoutFreshPosesIsWaiting() {
		assertEquals(TrackingStatus.WAITING_FOR_DATA, TrackingStatus.of(true, LISTENING, false));
	}

	@Test
	void listeningWithFreshPosesIsTracking() {
		assertEquals(TrackingStatus.TRACKING, TrackingStatus.of(true, LISTENING, true));
	}

	@Test
	void receiverStatusFactoriesCarryDetail() {
		assertEquals(ReceiverStatus.State.LISTENING, LISTENING.state());
		assertEquals("127.0.0.1:4242", LISTENING.detail());
		assertEquals(ReceiverStatus.State.FAILED, FAILED.state());
		assertEquals(ReceiverStatus.State.STOPPED, ReceiverStatus.stopped().state());
	}
}
