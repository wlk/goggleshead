package dev.langiewicz.goggleshead.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import org.junit.jupiter.api.Test;

class IpLiteralTest {

	@Test
	void parsesIpv4AndIpv6Literals() {
		assertEquals(InetAddress.ofLiteral("127.0.0.1"), IpLiteral.parse("127.0.0.1").orElseThrow());
		assertEquals(InetAddress.ofLiteral("::1"), IpLiteral.parse("::1").orElseThrow());
	}

	@Test
	void ignoresSurroundingWhitespace() {
		assertEquals(InetAddress.ofLiteral("127.0.0.1"), IpLiteral.parse(" 127.0.0.1 ").orElseThrow());
	}

	@Test
	void rejectsHostNamesWithoutLookingThemUp() {
		assertTrue(IpLiteral.parse("localhost").isEmpty());
		assertTrue(IpLiteral.parse("example.invalid").isEmpty());
	}

	@Test
	void rejectsMissingAndBlankText() {
		assertTrue(IpLiteral.parse(null).isEmpty());
		assertTrue(IpLiteral.parse("").isEmpty());
		assertTrue(IpLiteral.parse("   ").isEmpty());
	}
}
