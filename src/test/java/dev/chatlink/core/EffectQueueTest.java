package dev.chatlink.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class EffectQueueTest {
	@TempDir
	Path dir;

	@Test
	void survivesRestart() {
		Path f = dir.resolve("queue.json");
		EffectQueue q = new EffectQueue(f);
		q.add("{\"cmd\":\"spawn\"}", "spawn", "bob");
		q.add("tnt viewer=amy", "tnt", "amy");
		assertEquals(2, q.size());

		EffectQueue again = new EffectQueue(f);
		assertEquals(2, again.size());
		assertEquals("tnt", again.snapshot().get(1).effect);
		assertTrue(again.remove(again.snapshot().getFirst()));
		assertEquals(1, new EffectQueue(f).size());
		assertEquals(1, again.clear());
		assertEquals(0, new EffectQueue(f).size());
	}
}
