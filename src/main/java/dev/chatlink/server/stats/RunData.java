package dev.chatlink.server.stats;

import dev.chatlink.core.Json;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * ChatLink's own numbers for one world, stored in &lt;world&gt;/chatlink/run.json. Everything the
 * vanilla statistics already track (deaths, kills, distances...) is read from those instead.
 */
public final class RunData {
	public String runId = UUID.randomUUID().toString();

	// Streaks (in world calendar days)
	public long lastDeathDay = -1;
	public long longestStreak;
	public long lastDaySeen = -1;
	public boolean recordAnnounced;

	// Combat
	public double closestCallHp = -1;
	public String lastDeathCause = "";
	public String lastDeathKiller = "";
	public String lastDeathDim = "";
	public int lastDeathX, lastDeathY, lastDeathZ;
	public int revives;

	// Exploration
	public Set<String> biomes = new LinkedHashSet<>();
	public Map<String, Long> dimSeconds = new LinkedHashMap<>();
	public int deepestY = Integer.MAX_VALUE;
	public int highestY = Integer.MIN_VALUE;

	// Fun
	public int timesOnFire;
	public int fallsSurvived;
	public int creeperBlastsSurvived;
	public long menuMillis;

	// Progress
	public String lastAdv = "";

	// Chat scoreboard
	public int chatEffects;
	public int chatHelpful;
	public int chatHarmful;
	public double chatDamage;
	public int chatDeaths;
	public int chatMobsKilled;
	public Map<String, Integer> troublemakers = new LinkedHashMap<>();
	public Map<String, Integer> helpers = new LinkedHashMap<>();

	// Revive state
	public boolean awaitingRevive;

	private transient Path file;

	public static RunData load(Path file) {
		RunData d = Json.read(file, RunData.class);
		if (d == null) d = new RunData();
		if (d.biomes == null) d.biomes = new LinkedHashSet<>();
		if (d.dimSeconds == null) d.dimSeconds = new LinkedHashMap<>();
		if (d.troublemakers == null) d.troublemakers = new LinkedHashMap<>();
		if (d.helpers == null) d.helpers = new LinkedHashMap<>();
		if (d.runId == null || d.runId.isBlank()) d.runId = UUID.randomUUID().toString();
		d.file = file;
		return d;
	}

	public void save() {
		if (file != null) Json.write(file, this);
	}

	public static String top(Map<String, Integer> m) {
		return m.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
	}
}
