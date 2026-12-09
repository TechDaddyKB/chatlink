package dev.chatlink.server.effect;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.List;

import static dev.chatlink.server.effect.Effect.Category.MOB;

/** Mob spawns. Hostile mobs come in tiers; a command names either a tier (random mob) or a mob. */
final class SpawnEffects {
	private SpawnEffects() {
	}

	static void register() {
		EffectRegistry.add(new Effect("spawn", MOB, Tier.ANNOYING, "Hostile mobs (tier=low|medium|high|boss or mob=<id>, count=N)", true,
			c -> {
				String mob = c.cmd.get("mob");
				MobTier tier;
				String path;
				if (mob != null) {
					path = MobTier.normalize(mob);
					tier = MobTier.of(c.cfg, path);
					if (tier == null) return "mob_not_allowed";
				} else {
					tier = MobTier.parse(c.cmd.get("tier", "low"));
					if (tier == null) return "unknown_tier";
					List<String> list = existing(c, tier.mobs(c.cfg));
					if (list.isEmpty()) return "tier_list_empty";
					path = list.get(c.random.nextInt(list.size()));
				}
				if (!tier.enabled(c.cfg)) return "tier_disabled";
				EntityType<?> type = entity(path);
				if (type == null) return "unknown_mob";
				c.mobTier = tier;
				c.target = type;
				int max = tier == MobTier.BOSS ? 1 : c.cfg.maxMobsPerRedeem;
				c.amount = c.count(1, max);
				return null;
			},
			c -> c.mobTier.danger,
			c -> spawn(c, true)));

		EffectRegistry.add(new Effect("spawn_passive", MOB, Tier.HARMLESS, "Passive mobs (mob=<id> or random, count=N)", true,
			c -> {
				if (!c.cfg.passiveMobsEnabled) return "tier_disabled";
				String mob = c.cmd.get("mob");
				String path;
				if (mob != null) {
					path = MobTier.normalize(mob);
					if (c.cfg.mobsPassive.stream().map(MobTier::normalize).noneMatch(path::equals)) return "mob_not_allowed";
				} else {
					List<String> list = existing(c, c.cfg.mobsPassive);
					if (list.isEmpty()) return "tier_list_empty";
					path = list.get(c.random.nextInt(list.size()));
				}
				EntityType<?> type = entity(path);
				if (type == null) return "unknown_mob";
				c.target = type;
				c.amount = c.count(1, c.cfg.maxMobsPerRedeem);
				return null;
			},
			c -> Tier.HARMLESS,
			c -> spawn(c, false)));
	}

	private static Outcome spawn(EffectContext c, boolean hostile) {
		EntityType<?> type = (EntityType<?>) c.target;
		List<? extends Entity> spawned = ChatMobs.spawn(c, type, c.amount, ChatMobs.TAG_MOB, hostile && c.cfg.chatMobsTargetPlayer);
		if (spawned.isEmpty()) return Outcome.fail("spawn_failed");
		String name = type.getDescription().getString();
		return Outcome.done((spawned.size() > 1 ? spawned.size() + "× " : "aeiouAEIOU".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name);
	}

	/**
	 * The list's mobs that exist and are enabled in this world, as normalized ids. A random pick
	 * skips the rest: the armadillo before 1.20.5, or the breeze on 1.20.3-1.20.6 where it is
	 * only there with the 1.21 experiment switched on.
	 */
	static List<String> existing(EffectContext c, List<String> mobs) {
		return mobs.stream().map(MobTier::normalize).filter(m -> {
			EntityType<?> t = entity(m);
			return t != null && t.isEnabled(c.level.enabledFeatures());
		}).toList();
	}

	static EntityType<?> entity(String path) {
		Identifier id = Identifier.tryParse(path.contains(":") ? path : "minecraft:" + path);
		if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) return null;
		return dev.chatlink.compat.Mc.byId(BuiltInRegistries.ENTITY_TYPE, id);
	}
}
