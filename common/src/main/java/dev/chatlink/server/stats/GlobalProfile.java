package dev.chatlink.server.stats;

import dev.chatlink.core.Json;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Stats across all worlds ("runs"), stored outside any save in config/chatlink/profile.json.
 * Each run keeps its latest numbers; lifetime values are the sum over counted runs.
 */
public final class GlobalProfile {
	/** Run keys that are summed into life_* keys. */
	public static final Set<String> LIFETIME_KEYS = Set.of(
		"deaths", "hostile_kills", "passive_kills", "mob_kills", "player_kills", "bosses_killed", "totems_used",
		"damage_dealt", "damage_taken", "play_time_s", "dist_total_m", "dist_walk_m", "dist_sprint_m", "dist_swim_m",
		"dist_elytra_m", "dist_boat_m", "dist_horse_m", "dist_fall_m", "jumps", "blocks_mined", "diamonds_mined",
		"debris_mined", "items_crafted", "food_eaten", "animals_bred", "fish_caught", "trades", "adv_count",
		"sleeps", "times_on_fire", "falls_survived", "creeper_blasts_survived", "chat_effects", "chat_damage",
		"chat_deaths", "chat_mobs_killed", "revives", "biomes_found", "menu_time_s", "enchants");

	public static final class Run {
		public String name = "";
		public boolean hardcore;
		public boolean counted = true;
		public long started;
		public long lastPlayed;
		public int longestStreak;
		public Map<String, Double> totals = new LinkedHashMap<>();
	}

	public int version = 1;
	public Map<String, Run> runs = new LinkedHashMap<>();

	private transient Path file;

	public static GlobalProfile load(Path file) {
		GlobalProfile p = Json.read(file, GlobalProfile.class);
		if (p == null) p = new GlobalProfile();
		if (p.runs == null) p.runs = new LinkedHashMap<>();
		p.file = file;
		return p;
	}

	public synchronized void save() {
		if (file != null) Json.write(file, this);
	}

	public synchronized Run run(String id, String name, boolean hardcore, boolean counted) {
		Run r = runs.computeIfAbsent(id, k -> {
			Run n = new Run();
			n.started = System.currentTimeMillis();
			return n;
		});
		r.name = name;
		r.hardcore = hardcore;
		r.counted = counted;
		r.lastPlayed = System.currentTimeMillis();
		return r;
	}

	/** Copies the lifetime-relevant numbers of a live snapshot into its run record. */
	public synchronized void update(String runId, Map<String, Object> snapshot, int longestStreak) {
		Run r = runs.get(runId);
		if (r == null) return;
		for (String k : LIFETIME_KEYS) {
			Object v = snapshot.get(k);
			if (v instanceof Number n) r.totals.put(k, n.doubleValue());
		}
		r.longestStreak = Math.max(r.longestStreak, longestStreak);
		r.lastPlayed = System.currentTimeMillis();
	}

	/** life_* keys, runs and the best streak ever, over all counted runs. */
	public synchronized Map<String, Object> lifetime() {
		Map<String, Object> out = new LinkedHashMap<>();
		Map<String, Double> sums = new LinkedHashMap<>();
		for (String k : LIFETIME_KEYS) sums.put(k, 0.0);
		int counted = 0;
		int best = 0;
		String bestRun = "";
		for (Run r : runs.values()) {
			if (!r.counted) continue;
			counted++;
			r.totals.forEach((k, v) -> sums.merge(k, v, Double::sum));
			if (r.longestStreak > best) {
				best = r.longestStreak;
				bestRun = r.name;
			}
		}
		out.put("life_runs", counted);
		out.put("best_streak_ever", best);
		out.put("best_streak_world", bestRun);
		for (String k : LIFETIME_KEYS.stream().sorted().toList()) {
			double v = sums.getOrDefault(k, 0.0);
			out.put("life_" + k, StatTracker.num(v));
		}
		return out;
	}

	/** Best streak among counted runs other than {@code exceptRun}. */
	public synchronized int bestStreakExcept(String exceptRun) {
		int best = 0;
		for (Map.Entry<String, Run> e : runs.entrySet()) {
			if (e.getValue().counted && !e.getKey().equals(exceptRun)) best = Math.max(best, e.getValue().longestStreak);
		}
		return best;
	}
}
