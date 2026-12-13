package dev.langiewicz.goggleshead.core;

import java.net.InetAddress;
import java.util.Optional;

/** Parses IP address literals for the listener's bind address, without ever doing a DNS lookup. */
final class IpLiteral {

	private IpLiteral() {
	}

	/** The address {@code text} spells out (surrounding whitespace ignored); empty for host names and blanks. */
	static Optional<InetAddress> parse(String text) {
		if (text == null || text.isBlank()) {
			return Optional.empty();
		}
		try {
			return Optional.of(InetAddress.ofLiteral(text.trim()));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}
}
