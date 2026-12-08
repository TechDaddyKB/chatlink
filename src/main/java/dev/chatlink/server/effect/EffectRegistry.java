package dev.chatlink.server.effect;

import dev.chatlink.core.ChatLinkConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** All effects by id, plus a few aliases so Cuebot templates can use friendlier names. */
public final class EffectRegistry {
	private static final Map<String, Effect> EFFECTS = new LinkedHashMap<>();
	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	static {
		GiftEffects.register();
		SpawnEffects.register();
		InventoryEffects.register();
		ChaosEffects.register();
		alias("give_item", "give");
		alias("gift", "give");
		alias("mob", "spawn");
		alias("spawn_mob", "spawn");
		alias("spawn_hostile", "spawn");
		alias("passive", "spawn_passive");
		alias("effect", "potion");
		alias("teleport", "random_tp");
		alias("hiss", "creeper_hiss");
	}

	private EffectRegistry() {
	}

	/** Registers an effect whose tier never changes and that needs no preparation. */
	static void simple(String id, Effect.Category cat, Tier tier, String desc, Function<EffectContext, Outcome> run) {
		add(new Effect(id, cat, tier, desc, false, c -> null, c -> tier, run));
	}

	static void add(Effect e) {
		EFFECTS.put(e.id(), e);
	}

	static void alias(String alias, String id) {
		ALIASES.put(alias, id);
	}

	public static Effect get(String id) {
		if (id == null) return null;
		String k = id.toLowerCase(Locale.ROOT);
		Effect e = EFFECTS.get(k);
		return e != null ? e : EFFECTS.get(ALIASES.getOrDefault(k, ""));
	}

	public static Collection<Effect> all() {
		return Collections.unmodifiableCollection(EFFECTS.values());
	}

	/** Ids chat may use right now: switched on and at least one usable tier. */
	public static List<String> enabled(ChatLinkConfig c) {
		List<String> out = new ArrayList<>();
		for (Effect e : EFFECTS.values()) {
			if (usable(c, e)) out.add(e.id());
		}
		return out;
	}

	public static boolean usable(ChatLinkConfig c, Effect e) {
		if (!c.isEffectEnabled(e.id())) return false;
		if (e.mobTiers()) {
			if (e.id().equals("spawn_passive")) return c.passiveMobsEnabled;
			for (MobTier t : MobTier.values()) if (t.enabled(c)) return true;
			return false;
		}
		return e.baseTier().allowed(c);
	}
}
