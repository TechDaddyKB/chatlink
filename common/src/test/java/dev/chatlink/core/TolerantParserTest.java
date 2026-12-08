package dev.chatlink.core;

import dev.chatlink.core.protocol.Command;
import dev.chatlink.core.protocol.TolerantParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TolerantParserTest {
	@Test
	void validJson() {
		Command c = TolerantParser.parse("{\"cmd\":\"spawn\",\"tier\":\"medium\",\"viewer\":\"bob\",\"rewardId\":\"r1\",\"redemptionId\":\"x9\",\"count\":3}");
		assertNotNull(c);
		assertEquals("spawn", c.cmd());
		assertEquals("medium", c.get("tier"));
		assertEquals("bob", c.viewer());
		assertEquals(3, c.getInt("count", 1));
		assertEquals("r1", c.rewardId());
		assertTrue(c.refundable(), "a redemption id means channel points");
	}

	@Test
	void brokenJsonFromUnescapedViewerText() {
		// Cuebot fills %userInput% without escaping: the quotes inside msg break the JSON.
		String raw = "{\"cmd\":\"rename_item\",\"viewer\":\"bob\",\"redemptionId\":\"abc-1\",\"msg\":\"the \"best\" sword, ever\"}";
		Command c = TolerantParser.parse(raw);
		assertNotNull(c);
		assertEquals("rename_item", c.cmd());
		assertEquals("abc-1", c.redemptionId());
		assertEquals("the \"best\" sword, ever", c.msg());
	}

	@Test
	void brokenJsonWithFakeKeyInMessage() {
		String raw = "{\"cmd\":\"title\",\"viewer\":\"a\\\"b\",\"msg\":\"hi \"cmd\": nope\"}";
		Command c = TolerantParser.parse(raw);
		assertNotNull(c);
		assertEquals("title", c.cmd());
	}

	@Test
	void lineForm() {
		Command c = TolerantParser.parse("spawn tier=high viewer=\"Big Bob\" refundable=0 count=2 | free text here");
		assertNotNull(c);
		assertEquals("spawn", c.cmd());
		assertEquals("high", c.get("tier"));
		assertEquals("Big Bob", c.viewer());
		assertFalse(c.refundable());
		assertEquals("free text here", c.msg());
	}

	@Test
	void bitsSourceIsNotRefundable() {
		Command c = TolerantParser.parse("{\"cmd\":\"tnt\",\"viewer\":\"x\",\"source\":\"bits\",\"redemptionId\":\"\"}");
		assertNotNull(c);
		assertFalse(c.refundable());
		Command p = TolerantParser.parse("{\"cmd\":\"heal\",\"source\":\"points\"}");
		assertTrue(p.refundable());
	}

	@Test
	void garbage() {
		assertNull(TolerantParser.parse(""));
		assertNull(TolerantParser.parse("{}"));
		assertNull(TolerantParser.parse("key=value"));
		assertNull(TolerantParser.parse(null));
	}

	@Test
	void numbersAndBooleansAsStrings() {
		Command c = TolerantParser.parse("{\"cmd\":\"lightning\",\"direct\":true,\"refundable\":false}");
		assertTrue(Command.isTrue(c.get("direct")));
		assertFalse(c.refundable());
	}
}
