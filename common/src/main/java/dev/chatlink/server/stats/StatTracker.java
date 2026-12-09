package dev.chatlink.server.stats;

import dev.chatlink.compat.Mc;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds the flat stat map sent to Cuebot. Run (this world) keys are unprefixed; lifetime keys
 * start with {@code life_}. Every key below is always present so JSONPath lookups never miss.
 * Per-mob kill keys ({@code kills_zombie}) appear once that mob has been killed.
 */
public final class StatTracker {
	public static final Set<String> BOSSES = Set.of("minecraft:ender_dragon", "minecraft:wither", "minecraft:warden", "minecraft:elder_guardian");

	private static List<Item> foodItems;

	private StatTracker() {
	}

	public static long day(MinecraftServer server) {
		return Math.max(0, Mc.dayTime(server) / 24000L);
	}

	public static long daysSinceDeath(RunData d, long day) {
		return d.lastDeathDay < 0 ? day : Math.max(0, day - d.lastDeathDay);
	}

	public static Map<String, Object> snapshot(MinecraftServer server, ServerPlayer p, RunData d, boolean withPosition) {
		Map<String, Object> m = new LinkedHashMap<>();
		ServerStatsCounter s = p.getStats();
		long day = day(server);
		long since = daysSinceDeath(d, day);

		// --- headline
		m.put("world", server.getWorldData().getLevelName());
		m.put("hardcore", server.isHardcore());
		m.put("deaths", custom(s, Stats.DEATHS));
		m.put("day", day);
		m.put("days_since_death", since);
		m.put("longest_streak", Math.max(d.longestStreak, since));
		m.put("revives", d.revives);
		m.put("awaiting_revive", d.awaitingRevive);

		// --- kills
		int hostile = 0, passive = 0, bosses = 0;
		String topMob = "";
		int topMobCount = 0;
		Map<String, Object> perMob = new LinkedHashMap<>();
		String deadliest = "";
		int deadliestCount = 0;
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			int k = s.getValue(Stats.ENTITY_KILLED, type);
			int kb = s.getValue(Stats.ENTITY_KILLED_BY, type);
			Identifier id = EntityType.getKey(type);
			if (kb > deadliestCount) {
				deadliestCount = kb;
				deadliest = id.getPath();
			}
			// Every mob gets a key, 0 included, so a full snapshot always has the complete list.
			if (isMob(server, type)) perMob.put("kills_" + id.getPath(), k);
			if (k <= 0 || dev.chatlink.compat.Compat.is(type, "player")) continue;
			if (type.getCategory() == MobCategory.MONSTER) hostile += k;
			else passive += k;
			if (BOSSES.contains(id.toString())) bosses += k;
			if (k > topMobCount) {
				topMobCount = k;
				topMob = id.getPath();
			}
		}
		m.put("hostile_kills", hostile);
		m.put("passive_kills", passive);
		m.put("mob_kills", custom(s, Stats.MOB_KILLS));
		m.put("player_kills", custom(s, Stats.PLAYER_KILLS));
		m.put("bosses_killed", bosses);
		m.put("top_kill_mob", topMob);
		m.put("top_kill_count", topMobCount);

		// --- combat detail
		m.put("damage_dealt", round1(custom(s, Stats.DAMAGE_DEALT) / 20.0)); // stat is tenths of a health point; /20 = hearts
		m.put("damage_taken", round1(custom(s, Stats.DAMAGE_TAKEN) / 20.0));
		m.put("damage_blocked", round1(custom(s, Stats.DAMAGE_BLOCKED_BY_SHIELD) / 20.0));
		m.put("closest_call", d.closestCallHp < 0 ? "" : round1(d.closestCallHp / 2.0));
		m.put("deadliest_mob", deadliest);
		m.put("deadliest_mob_kills", deadliestCount);
		m.put("last_death_cause", d.lastDeathCause);
		m.put("last_death_killer", d.lastDeathKiller);
		m.put("last_death_x", d.lastDeathX);
		m.put("last_death_y", d.lastDeathY);
		m.put("last_death_z", d.lastDeathZ);
		m.put("last_death_dim", d.lastDeathDim);
		m.put("totems_used", s.getValue(Stats.ITEM_USED, Items.TOTEM_OF_UNDYING));
		m.put("health", round1(p.getHealth() / 2.0));
		m.put("max_health", round1(p.getMaxHealth() / 2.0));
		m.put("food", p.getFoodData().getFoodLevel());

		// --- travel (vanilla stores centimetres)
		long total = 0;
		// Vanilla's ids (minecraft:<name>_one_cm); stats a version lacks (happy ghast before 1.21.6,
		// nautilus before 1.21.11) read 0, so every key is always present.
		String[][] dist = {
			{"walk", "walk"}, {"sprint", "sprint"}, {"crouch", "crouch"}, {"swim", "swim"},
			{"walk_on_water", "walk_on_water"}, {"walk_under_water", "walk_under_water"}, {"climb", "climb"},
			{"fall", "fall"}, {"fly", "fly"}, {"elytra", "aviate"}, {"boat", "boat"}, {"horse", "horse"},
			{"minecart", "minecart"}, {"pig", "pig"}, {"strider", "strider"}, {"happy_ghast", "happy_ghast"},
			{"nautilus", "nautilus"}};
		for (String[] e : dist) {
			int cm = customByName(s, e[1] + "_one_cm");
			total += cm;
			m.put("dist_" + e[0] + "_m", cm / 100);
		}
		m.put("dist_total_m", total / 100);
		m.put("dist_total_km", round1(total / 100000.0));

		// --- exploration
		BlockPos pos = p.blockPosition();
		String dim = p.level().dimension().identifier().getPath();
		m.put("dimension", dim);
		m.put("biome", p.level().getBiome(pos).unwrapKey().map(k -> k.identifier().getPath()).orElse(""));
		if (withPosition) {
			m.put("x", pos.getX());
			m.put("y", pos.getY());
			m.put("z", pos.getZ());
		} else {
			m.put("x", "");
			m.put("y", "");
			m.put("z", "");
		}
		m.put("biomes_found", d.biomes.size());
		m.put("deepest_y", d.deepestY == Integer.MAX_VALUE ? "" : d.deepestY);
		m.put("highest_y", d.highestY == Integer.MIN_VALUE ? "" : d.highestY);
		m.put("time_overworld_min", d.dimSeconds.getOrDefault("overworld", 0L) / 60);
		m.put("time_nether_min", d.dimSeconds.getOrDefault("the_nether", 0L) / 60);
		m.put("time_end_min", d.dimSeconds.getOrDefault("the_end", 0L) / 60);

		// --- gathering and progress
		int mined = 0;
		for (Block b : BuiltInRegistries.BLOCK) mined += s.getValue(Stats.BLOCK_MINED, b);
		m.put("blocks_mined", mined);
		m.put("diamonds_mined", s.getValue(Stats.BLOCK_MINED, Blocks.DIAMOND_ORE) + s.getValue(Stats.BLOCK_MINED, Blocks.DEEPSLATE_DIAMOND_ORE));
		m.put("debris_mined", s.getValue(Stats.BLOCK_MINED, Blocks.ANCIENT_DEBRIS));
		m.put("iron_mined", s.getValue(Stats.BLOCK_MINED, Blocks.IRON_ORE) + s.getValue(Stats.BLOCK_MINED, Blocks.DEEPSLATE_IRON_ORE));
		int crafted = 0;
		for (Item i : BuiltInRegistries.ITEM) crafted += s.getValue(Stats.ITEM_CRAFTED, i);
		m.put("items_crafted", crafted);
		int eaten = 0;
		for (Item i : foods()) eaten += s.getValue(Stats.ITEM_USED, i);
		m.put("food_eaten", eaten + custom(s, Stats.EAT_CAKE_SLICE));
		m.put("animals_bred", custom(s, Stats.ANIMALS_BRED));
		m.put("fish_caught", custom(s, Stats.FISH_CAUGHT));
		m.put("trades", custom(s, Stats.TRADED_WITH_VILLAGER));
		m.put("enchants", custom(s, Stats.ENCHANT_ITEM));
		int[] adv = advancements(server, p);
		m.put("adv_count", adv[0]);
		m.put("adv_total", adv[1]);
		m.put("last_adv", d.lastAdv);
		m.put("xp_level", p.experienceLevel);
		int playTicks = custom(s, Stats.PLAY_TIME);
		m.put("play_time_s", playTicks / 20);
		m.put("play_time", hms(playTicks / 20));

		// --- fun
		m.put("jumps", custom(s, Stats.JUMP));
		m.put("sleeps", custom(s, Stats.SLEEP_IN_BED));
		m.put("times_on_fire", d.timesOnFire);
		m.put("falls_survived", d.fallsSurvived);
		m.put("creeper_blasts_survived", d.creeperBlastsSurvived);
		m.put("menu_time_s", d.menuMillis / 1000);
		m.put("menu_time", hms(d.menuMillis / 1000));
		m.put("cake_slices", custom(s, Stats.EAT_CAKE_SLICE));
		m.put("chests_opened", custom(s, Stats.OPEN_CHEST));
		m.put("items_dropped", custom(s, Stats.DROP));
		m.put("bells_rung", custom(s, Stats.BELL_RING));
		m.put("records_played", custom(s, Stats.PLAY_RECORD));
		m.put("villagers_talked", custom(s, Stats.TALKED_TO_VILLAGER));
		m.put("flowers_potted", custom(s, Stats.POT_FLOWER));
		m.put("crouch_time_s", custom(s, Stats.CROUCH_TIME) / 20);

		// --- chat scoreboard
		m.put("chat_effects", d.chatEffects);
		m.put("chat_helpful", d.chatHelpful);
		m.put("chat_harmful", d.chatHarmful);
		m.put("chat_damage", round1(d.chatDamage / 2.0));
		m.put("chat_deaths", d.chatDeaths);
		m.put("chat_mobs_killed", d.chatMobsKilled);
		m.put("top_troublemaker", RunData.top(d.troublemakers));
		m.put("top_helper", RunData.top(d.helpers));

		m.putAll(perMob);
		return m;
	}

	private static java.util.Set<EntityType<?>> mobTypes;

	/**
	 * Living mobs (not players, armor stands, boats, items...) enabled in this world. 26.3 has no
	 * class information on EntityType, so each summonable type is created once (never added to the
	 * world) and kept if it is a Mob. Cached for the session.
	 */
	private static boolean isMob(MinecraftServer server, EntityType<?> type) {
		if (mobTypes == null) {
			java.util.Set<EntityType<?>> found = new java.util.HashSet<>();
			var level = server.overworld();
			for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
				if (!t.canSummon() || !t.isEnabled(server.getWorldData().enabledFeatures())) continue;
				try {
					var e = dev.chatlink.compat.Mc.create(t, level);
					if (e instanceof net.minecraft.world.entity.Mob) found.add(t);
					if (e != null) e.discard();
				} catch (Throwable ignored) {
					// a type that cannot be built outside the world is not something you kill
				}
			}
			mobTypes = found;
		}
		return mobTypes.contains(type);
	}

	/** [done, total] over advancements that have a display (recipes are excluded). */
	private static int[] advancements(MinecraftServer server, ServerPlayer p) {
		int done = 0, total = 0;
		for (AdvancementHolder h : server.getAdvancements().getAllAdvancements()) {
			if (dev.chatlink.compat.Compat.advancementDisplay(h).isEmpty()) continue;
			total++;
			if (p.getAdvancements().getOrStartProgress(h).isDone()) done++;
		}
		return new int[]{done, total};
	}

	private static List<Item> foods() {
		if (foodItems == null) {
			List<Item> l = new ArrayList<>();
			for (Item i : BuiltInRegistries.ITEM) {
				if (dev.chatlink.compat.Mc.isFood(i)) l.add(i);
			}
			foodItems = l;
		}
		return foodItems;
	}

	private static int custom(ServerStatsCounter s, Identifier id) {
		return s.getValue(Stats.CUSTOM, id);
	}

	private static int customByName(ServerStatsCounter s, String name) {
		Identifier id = dev.chatlink.compat.Mc.id("minecraft", name);
		return net.minecraft.core.registries.BuiltInRegistries.CUSTOM_STAT.containsKey(id) ? custom(s, id) : 0;
	}

	public static Object num(double v) {
		if (v == Math.rint(v) && Math.abs(v) < 1e15) return (long) v;
		return round1(v);
	}

	public static double round1(double v) {
		return Math.round(v * 10.0) / 10.0;
	}

	public static String hms(long seconds) {
		long h = seconds / 3600, mnt = (seconds % 3600) / 60;
		return h > 0 ? String.format(Locale.ROOT, "%dh %02dm", h, mnt) : String.format(Locale.ROOT, "%dm", mnt);
	}
}
