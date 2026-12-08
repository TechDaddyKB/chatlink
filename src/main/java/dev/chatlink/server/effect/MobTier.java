package dev.chatlink.server.effect;

import dev.chatlink.core.ChatLinkConfig;

import java.util.List;
import java.util.Locale;

/** Hostile mob tiers chat can buy. Mob lists are editable in the settings. */
public enum MobTier {
	LOW(Tier.ANNOYING), MEDIUM(Tier.ANNOYING), HIGH(Tier.DANGEROUS), BOSS(Tier.LETHAL);

	/** Danger tier used by the safety rails (the on/off switch is the mob tier's own). */
	public final Tier danger;

	MobTier(Tier danger) {
		this.danger = danger;
	}

	public List<String> mobs(ChatLinkConfig c) {
		return switch (this) {
			case LOW -> c.mobsLow;
			case MEDIUM -> c.mobsMedium;
			case HIGH -> c.mobsHigh;
			case BOSS -> c.mobsBoss;
		};
	}

	public boolean enabled(ChatLinkConfig c) {
		return switch (this) {
			case LOW -> c.mobLowEnabled;
			case MEDIUM -> c.mobMediumEnabled;
			case HIGH -> c.mobHighEnabled;
			case BOSS -> c.mobBossEnabled;
		};
	}

	public static MobTier parse(String s) {
		if (s == null) return null;
		return switch (s.trim().toLowerCase(Locale.ROOT)) {
			case "low", "l", "1", "easy" -> LOW;
			case "medium", "med", "m", "2", "normal" -> MEDIUM;
			case "high", "h", "3", "hard" -> HIGH;
			case "boss", "b", "4" -> BOSS;
			default -> null;
		};
	}

	/** Tier whose list contains the mob (by path, e.g. "zombie"), or null. */
	public static MobTier of(ChatLinkConfig c, String mobPath) {
		for (MobTier t : values()) {
			for (String m : t.mobs(c)) {
				if (normalize(m).equals(mobPath)) return t;
			}
		}
		return null;
	}

	public static String normalize(String id) {
		String s = id.trim().toLowerCase(Locale.ROOT);
		return s.startsWith("minecraft:") ? s.substring(10) : s;
	}

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}
}
