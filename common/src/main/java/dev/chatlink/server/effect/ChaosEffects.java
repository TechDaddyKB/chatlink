package dev.chatlink.server.effect;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static dev.chatlink.server.effect.Effect.Category.CHAOS;

/** World and player chaos. */
final class ChaosEffects {
	/** Bad potion effects and their danger tier. */
	static final Map<String, Tier> DEBUFFS = new LinkedHashMap<>();

	static {
		for (String s : List.of("slowness", "mining_fatigue", "nausea", "blindness", "hunger", "weakness", "glowing", "darkness", "bad_omen", "unluck", "infested", "oozing", "weaving", "wind_charged")) {
			DEBUFFS.put(s, Tier.ANNOYING);
		}
		DEBUFFS.put("levitation", Tier.DANGEROUS);
		DEBUFFS.put("poison", Tier.DANGEROUS);
	}

	private ChaosEffects() {
	}

	static void register() {
		EffectRegistry.add(new Effect("weather", CHAOS, Tier.HARMLESS, "Change the weather (type=clear|rain|thunder)", false,
			c -> {
				String t = c.cmd.get("type", c.cmd.get("weather", List.of("clear", "rain", "thunder").get(c.random.nextInt(3)))).toLowerCase(Locale.ROOT);
				if (!List.of("clear", "rain", "thunder").contains(t)) return "unknown_weather";
				c.target = t;
				return null;
			},
			c -> c.target.equals("thunder") ? Tier.ANNOYING : Tier.HARMLESS,
			c -> {
				String t = (String) c.target;
				int dur = c.seconds(300) * 20;
				switch (t) {
					case "clear" -> c.server.setWeatherParameters(dur, 0, false, false);
					case "rain" -> c.server.setWeatherParameters(0, dur, true, false);
					default -> c.server.setWeatherParameters(0, dur, true, true);
				}
				return Outcome.done("made it " + (t.equals("clear") ? "sunny" : t.equals("rain") ? "rain" : "storm"));
			}));

		// time: moves forward to the next day/noon/night/midnight, like sleeping, so the day count never goes back.
		EffectRegistry.add(new Effect("time", CHAOS, Tier.HARMLESS, "Skip ahead to day|noon|night|midnight", false,
			c -> {
				String t = c.cmd.get("to", c.cmd.get("time", "night")).toLowerCase(Locale.ROOT);
				int target = switch (t) {
					case "day", "morning", "sunrise" -> 1000;
					case "noon" -> 6000;
					case "night", "sunset", "evening" -> 13000;
					case "midnight" -> 18000;
					default -> -1;
				};
				if (target < 0) return "unknown_time";
				c.target = t;
				c.amount = target;
				return null;
			},
			c -> c.amount >= 13000 ? Tier.ANNOYING : Tier.HARMLESS,
			c -> {
				if (!skipTo(c.server, c.amount)) return Outcome.fail("no_clock");
				return Outcome.done("set the time to " + c.target);
			}));

		EffectRegistry.add(new Effect("lightning", CHAOS, Tier.DANGEROUS, "Lightning strike next to you (direct=1 hits you: lethal tier)", false,
			c -> null,
			c -> dev.chatlink.core.protocol.Command.isTrue(c.cmd.get("direct")) ? Tier.LETHAL : Tier.DANGEROUS,
			c -> {
				boolean direct = dev.chatlink.core.protocol.Command.isTrue(c.cmd.get("direct"));
				LightningBolt bolt = dev.chatlink.compat.Compat.<LightningBolt>entity("lightning_bolt").create(c.level, EntitySpawnReason.EVENT);
				if (bolt == null) return Outcome.fail("spawn_failed");
				Vec3 at = c.player.position();
				if (!direct) {
					double a = c.random.nextDouble() * Math.PI * 2;
					double d = 3 + c.random.nextDouble() * 2;
					at = at.add(Math.cos(a) * d, 0, Math.sin(a) * d);
				}
				bolt.snapTo(at);
				ChatMobs.tag(bolt, ChatMobs.TAG_CHAOS, c.viewer);
				c.level.addFreshEntity(bolt);
				return Outcome.done(direct ? "struck you with lightning" : "called lightning down next to you");
			}));

		EffectRegistry.add(new Effect("potion", CHAOS, Tier.ANNOYING, "Bad potion effect (effect=slowness|blindness|levitation|... seconds=N)", false,
			c -> {
				String name = c.cmd.get("effect");
				if (name == null) {
					List<String> ok = DEBUFFS.entrySet().stream().filter(e -> e.getValue().allowed(c.cfg)).map(Map.Entry::getKey).toList();
					if (ok.isEmpty()) return "tier_disabled";
					name = ok.get(c.random.nextInt(ok.size()));
				}
				name = name.toLowerCase(Locale.ROOT).replace("minecraft:", "");
				Tier t = DEBUFFS.get(name);
				if (t == null) return "effect_not_allowed";
				Holder<MobEffect> h = GiftEffects.mobEffect(name);
				if (h == null) return "unknown_effect";
				c.target = h;
				c.tier = t;
				return null;
			},
			c -> c.tier,
			c -> GiftEffects.applyEffect(c, 15)));

		EffectRegistry.simple("launch", CHAOS, Tier.DANGEROUS, "Launch you into the air (power=1-4)", c -> {
			double power = Math.max(0.5, Math.min(4.0, c.cmd.getDouble("power", 1.5)));
			c.player.setDeltaMovement(c.player.getDeltaMovement().add(0, power, 0));
			c.player.connection.send(new ClientboundSetEntityMotionPacket(c.player));
			return Outcome.done("launched you into the sky");
		});

		EffectRegistry.simple("random_tp", CHAOS, Tier.DANGEROUS, "Teleport to a random safe spot (radius=8-256)", c -> {
			int radius = Math.max(8, Math.min(256, c.cmd.getInt("radius", 32)));
			BlockPos p = ChatMobs.teleportPos(c.level, c.player, radius, c.random);
			if (p == null) return Outcome.fail("no_safe_spot");
			int dist = (int) Math.sqrt(p.distSqr(c.player.blockPosition()));
			c.player.teleportTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
			c.player.resetFallDistance();
			return Outcome.done("teleported you " + dist + " blocks away");
		});

		EffectRegistry.simple("tnt", CHAOS, Tier.LETHAL, "Primed TNT at your feet (fuse=seconds, default 3)", c -> {
			PrimedTnt tnt = dev.chatlink.compat.Compat.<net.minecraft.world.entity.item.PrimedTnt>entity("tnt").create(c.level, EntitySpawnReason.EVENT);
			if (tnt == null) return Outcome.fail("spawn_failed");
			tnt.snapTo(c.player.position());
			tnt.setFuse(Math.max(20, Math.min(200, c.cmd.getInt("fuse", 3) * 20)));
			ChatMobs.tag(tnt, ChatMobs.TAG_CHAOS, c.viewer);
			c.level.addFreshEntity(tnt);
			return Outcome.done("lit TNT at your feet");
		});

		EffectRegistry.simple("creeper_hiss", CHAOS, Tier.HARMLESS, "A creeper hiss right behind you (it's fake)", c -> {
			Vec3 at = ChatMobs.behind(c.player, 1.5);
			c.level.playSound(null, at.x, at.y, at.z, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1.0f, 1.0f);
			return Outcome.done("hissed behind you");
		});

		EffectRegistry.simple("hunger_drain", CHAOS, Tier.ANNOYING, "Drain hunger (amount=food points, default 10)", c -> {
			int amount = Math.max(1, Math.min(20, c.cmd.getInt("amount", 10)));
			var food = c.player.getFoodData();
			food.setFoodLevel(Math.max(0, food.getFoodLevel() - amount));
			food.setSaturation(0f);
			return Outcome.done("drained your hunger");
		});

		EffectRegistry.simple("fire", CHAOS, Tier.DANGEROUS, "Set you on fire (seconds=1-8)", c -> {
			int secs = Math.max(1, Math.min(8, c.cmd.getInt("seconds", 4)));
			c.player.igniteForSeconds(secs);
			return Outcome.done("set you on fire");
		});

		EffectRegistry.simple("freeze", CHAOS, Tier.ANNOYING, "Nearly freeze you in place (seconds=N, default 8)", c -> {
			int secs = c.seconds(8);
			var slow = GiftEffects.mobEffect("slowness");
			var fatigue = GiftEffects.mobEffect("mining_fatigue");
			if (slow != null) c.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(slow, secs * 20, 5));
			if (fatigue != null) c.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(fatigue, secs * 20, 2));
			return Outcome.timed("froze you for " + secs + "s", secs);
		});

		for (String[] t : new String[][]{{"invert_mouse", "inverted your mouse"}, {"spin", "spun you around"}, {"slow_mouse", "slowed your mouse"}}) {
			EffectRegistry.simple(t[0], CHAOS, Tier.ANNOYING, "Client trick: " + t[1] + " (seconds=N)", c -> {
				int secs = c.seconds(t[0].equals("spin") ? 5 : 20);
				if (!c.client.trick(t[0], secs)) return Outcome.fail("no_client");
				return Outcome.timed(t[1] + " for " + secs + "s", secs);
			});
		}

		EffectRegistry.simple("title", CHAOS, Tier.HARMLESS, "Show the viewer's message big on screen (msg=text)", c -> {
			String text = EffectContext.cleanText(c.cmd.msg(), 60);
			if (text.isEmpty()) return Outcome.fail("empty_message");
			c.player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
			c.player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text)));
			c.player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("— " + c.viewer)));
			return Outcome.done("said \"" + text + "\"");
		});
	}

	/** Moves the overworld clock forward to the next given time of day. */
	static boolean skipTo(MinecraftServer server, int timeOfDay) {
		var holder = server.registryAccess().get(WorldClocks.OVERWORLD);
		if (holder.isEmpty()) return false;
		long now = server.overworld().getOverworldClockTime();
		long target = (now / 24000L) * 24000L + timeOfDay;
		if (target <= now) target += 24000L;
		server.clockManager().setTotalTicks(holder.get(), target);
		return true;
	}
}
