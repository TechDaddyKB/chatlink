package dev.chatlink.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Bits (non-refundable) effects waiting to run, saved to config/chatlink/queue.json so they
 * survive quitting or a crash. Thread-safe: filled from the WebSocket thread when no world is
 * open, drained on the server thread.
 */
public final class EffectQueue {
	public static final class Entry {
		public String raw;
		public long receivedAt;
		public String effect;
		public String viewer;
		/** Why it is held right now (shown in /chatlink queue), empty when it is simply waiting its turn. */
		public transient String heldReason = "";

		public Entry() {
		}

		Entry(String raw, String effect, String viewer) {
			this.raw = raw;
			this.effect = effect;
			this.viewer = viewer;
			this.receivedAt = System.currentTimeMillis();
		}
	}

	private static final class Saved {
		List<Entry> entries = new ArrayList<>();
	}

	private final Path file;
	private final List<Entry> entries;

	public EffectQueue(Path file) {
		this.file = file;
		Saved s = Json.read(file, Saved.class);
		this.entries = s == null || s.entries == null ? new ArrayList<>() : new ArrayList<>(s.entries);
		entries.removeIf(e -> e == null || e.raw == null);
	}

	public synchronized void add(String raw, String effect, String viewer) {
		entries.add(new Entry(raw, effect, viewer));
		save();
	}

	public synchronized List<Entry> snapshot() {
		return new ArrayList<>(entries);
	}

	public synchronized boolean remove(Entry e) {
		boolean removed = entries.remove(e);
		if (removed) save();
		return removed;
	}

	public synchronized int clear() {
		int n = entries.size();
		entries.clear();
		save();
		return n;
	}

	public synchronized int size() {
		return entries.size();
	}

	private void save() {
		Saved s = new Saved();
		s.entries = new ArrayList<>(entries);
		Json.write(file, s);
	}
}
