package dev.langiewicz.goggleshead.client;

import dev.langiewicz.goggleshead.core.UdpPoseReceiver;

/** Opens a UDP listener; lets the controller restart it when the address or port changes. */
@FunctionalInterface
public interface ReceiverFactory {

	/** Never throws: a listener that cannot bind reports it through {@link UdpPoseReceiver#status()}. */
	UdpPoseReceiver start(String bindAddress, int port);
}
