package dev.chatlink.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every setting of the mod. Stored as config/chatlink/chatlink.json; edited through Mod Menu.
 * Fields are public so Gson and the settings screen can bind to them directly.
 */
public final class ChatLinkConfig {
	public enum ReviveMode { AUTO, CHAT, IN_PLACE }

	public enum HudCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

	// Connection
	public boolean connectionEnabled = true;
	public String serverUrl = "ws://127.0.0.1:9000/";
	public int reconnectSeconds = 30;
	public int statBatchSeconds = 5;
	public boolean sendPosition = true;

	// Stats
	/** Count worlds that are not hardcore in the lifetime profile (off keeps test worlds out). */
	public boolean countNonHardcoreWorlds = false;

	// Danger tiers chat may use
	public boolean allowHelpful = true;
	public boolean allowHarmless = true;
	public boolean allowAnnoying = true;
	public boolean allowDangerous = true;
	public boolean allowLethal = false;

	// Hostile mob tiers
	public boolean mobLowEnabled = true;
	public boolean mobMediumEnabled = true;
	public boolean mobHighEnabled = true;
	public boolean mobBossEnabled = false;
	public boolean passiveMobsEnabled = true;
	public List<String> mobsLow = new ArrayList<>(List.of("zombie", "skeleton", "spider", "slime", "silverfish"));
	public List<String> mobsMedium = new ArrayList<>(List.of("creeper", "witch", "enderman", "drowned", "husk", "stray", "pillager", "phantom"));
	public List<String> mobsHigh = new ArrayList<>(List.of("blaze", "wither_skeleton", "vindicator", "evoker", "ravager", "piglin_brute", "breeze", "ghast"));
	public List<String> mobsBoss = new ArrayList<>(List.of("warden", "wither", "elder_guardian"));
	public List<String> mobsPassive = new ArrayList<>(List.of("chicken", "cow", "pig", "sheep", "rabbit", "fox", "frog", "goat", "llama", "armadillo", "turtle", "mooshroom"));
	public int maxMobsPerRedeem = 5;
	public int spawnMinDistance = 4;
	public int spawnMaxDistance = 10;
	public boolean chatMobsTargetPlayer = true;

	// Gifts: "item_id count"
	public List<String> giftJunk = new ArrayList<>(List.of("dirt 16", "rotten_flesh 8", "poisonous_potato 4", "dead_bush 4", "wheat_seeds 16", "gravel 16", "kelp 8", "string 4", "bone 4", "stick 16"));
	public List<String> giftUseful = new ArrayList<>(List.of("bread 8", "torch 16", "cooked_beef 8", "oak_log 16", "iron_ingot 4", "arrow 16", "coal 8", "golden_carrot 4", "shield 1", "water_bucket 1"));
	public List<String> giftRare = new ArrayList<>(List.of("diamond 2", "golden_apple 1", "ender_pearl 4", "totem_of_undying 1", "netherite_scrap 1", "diamond_pickaxe 1", "experience_bottle 16", "name_tag 1"));
	public int maxItemsPerRedeem = 64;

	/** Per-effect switches, keyed by effect id. A missing key means enabled. */
	public Map<String, Boolean> effectEnabled = new LinkedHashMap<>();

	// Timed effects
	public int defaultEffectSeconds = 30;
	public int maxEffectSeconds = 300;

	// Safety rails (apply to channel-point effects; bits effects skip them)
	public boolean railsEnabled = true;
	public int graceJoinSeconds = 30;
	public int graceReviveSeconds = 30;
	public int graceDimensionSeconds = 10;
	public int graceSleepSeconds = 5;
	/** Health points (2 = one heart) below which dangerous effects and high/boss mobs are held. */
	public int lowHealthThreshold = 8;
	public int harmfulGapSeconds = 10;
	public int maxLiveChatMobs = 30;

	// Waiting and queue
	public int refundWaitSeconds = 60;
	public boolean waitWhileInMenus = true;
	public int paidSpacingSeconds = 5;
	public boolean paidChaosMode = false;

	// Revive
	public ReviveMode reviveMode = ReviveMode.CHAT;
	public int reviveHealth = 10;
	public int reviveInvulnerableSeconds = 5;

	// Feedback
	public boolean feedbackChatLine = true;
	public boolean feedbackToast = true;
	public boolean feedbackSound = true;
	public boolean feedbackNameTags = true;
	public boolean feedbackGiftLore = true;

	// HUD
	public boolean hudEnabled = true;
	public HudCorner hudCorner = HudCorner.TOP_LEFT;
	public int hudOffsetX = 4;
	public int hudOffsetY = 4;

	// ---------------------------------------------------------------- persistence

	private transient Path file;

	public static ChatLinkConfig load(Path file) {
		ChatLinkConfig cfg = Json.read(file, ChatLinkConfig.class);
		if (cfg == null) cfg = new ChatLinkConfig();
		cfg.file = file;
		cfg.sanitize();
		cfg.save(); // writes new defaults for keys added in later versions
		return cfg;
	}

	public void save() {
		if (file != null) Json.write(file, this);
	}

	public boolean isEffectEnabled(String id) {
		return effectEnabled.getOrDefault(id, Boolean.TRUE);
	}

	private void sanitize() {
		if (serverUrl == null || serverUrl.isBlank()) serverUrl = "ws://127.0.0.1:9000/";
		reconnectSeconds = Math.max(5, reconnectSeconds);
		statBatchSeconds = Math.max(1, statBatchSeconds);
		if (effectEnabled == null) effectEnabled = new LinkedHashMap<>();
		if (reviveMode == null) reviveMode = ReviveMode.CHAT;
		if (hudCorner == null) hudCorner = HudCorner.TOP_LEFT;
		spawnMinDistance = Math.max(1, spawnMinDistance);
		spawnMaxDistance = Math.max(spawnMinDistance, spawnMaxDistance);
		for (List<String> l : List.of(mobsLow, mobsMedium, mobsHigh, mobsBoss, mobsPassive, giftJunk, giftUseful, giftRare)) {
			if (l != null) l.removeIf(s -> s == null || s.isBlank());
		}
		if (mobsLow == null) mobsLow = new ArrayList<>();
		if (mobsMedium == null) mobsMedium = new ArrayList<>();
		if (mobsHigh == null) mobsHigh = new ArrayList<>();
		if (mobsBoss == null) mobsBoss = new ArrayList<>();
		if (mobsPassive == null) mobsPassive = new ArrayList<>();
		if (giftJunk == null) giftJunk = new ArrayList<>();
		if (giftUseful == null) giftUseful = new ArrayList<>();
		if (giftRare == null) giftRare = new ArrayList<>();
	}
}
