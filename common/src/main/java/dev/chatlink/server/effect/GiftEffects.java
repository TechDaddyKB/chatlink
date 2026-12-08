package dev.chatlink.server.effect;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.Locale;

import static dev.chatlink.server.effect.Effect.Category.GIFT;

/** Things chat does to help. */
final class GiftEffects {
	static final List<String> BUFFS = List.of("speed", "haste", "strength", "regeneration", "resistance", "fire_resistance",
		"water_breathing", "night_vision", "jump_boost", "absorption", "health_boost", "saturation", "luck", "slow_falling", "dolphins_grace", "conduit_power", "hero_of_the_village");

	private GiftEffects() {
	}

	static void register() {
		// give: item=<id> [count=N] or tier=junk|useful|rare (random entry of that list)
		EffectRegistry.add(new Effect("give", GIFT, Tier.HARMLESS, "Give an item (tier=junk|useful|rare or item=<id> count=N)", false,
			c -> {
				String item = c.cmd.get("item");
				ItemStack stack;
				if (item != null) {
					stack = Items2.parse(item);
					if (stack == null) return "unknown_item";
					var it = stack.getItem();
					if (!Items2.listed(c.cfg.giftJunk, it) && !Items2.listed(c.cfg.giftUseful, it) && !Items2.listed(c.cfg.giftRare, it)) return "item_not_allowed";
					stack.setCount(c.count(stack.getCount(), c.cfg.maxItemsPerRedeem));
					c.tier = Items2.listed(c.cfg.giftJunk, it) ? Tier.HARMLESS : Tier.HELPFUL;
				} else {
					String tier = c.cmd.get("tier", "useful").toLowerCase(Locale.ROOT);
					List<String> list = switch (tier) {
						case "junk", "trash", "low" -> c.cfg.giftJunk;
						case "rare", "high", "epic" -> c.cfg.giftRare;
						default -> c.cfg.giftUseful;
					};
					if (list.isEmpty()) return "gift_list_empty";
					stack = Items2.parse(list.get(c.random.nextInt(list.size())));
					if (stack == null) return "unknown_item";
					c.tier = list == c.cfg.giftJunk ? Tier.HARMLESS : Tier.HELPFUL;
				}
				c.target = stack;
				return null;
			},
			c -> c.tier,
			c -> {
				ItemStack stack = (ItemStack) c.target;
				if (c.cfg.feedbackGiftLore) stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Gift from " + c.viewer))));
				String desc = Items2.describe(stack);
				Items2.give(c.player, stack);
				return Outcome.done("gave " + desc);
			}));

		EffectRegistry.simple("heal", GIFT, Tier.HELPFUL, "Heal (amount=hearts, default full)", c -> {
			int hearts = c.cmd.getInt("amount", c.cmd.getInt("hearts", 0));
			float amount = hearts > 0 ? hearts * 2f : c.player.getMaxHealth();
			c.player.heal(amount);
			return Outcome.done(hearts > 0 ? "healed " + hearts + " hearts" : "healed you fully");
		});

		EffectRegistry.simple("feed", GIFT, Tier.HELPFUL, "Fill hunger and saturation", c -> {
			c.player.getFoodData().setFoodLevel(20);
			c.player.getFoodData().setSaturation(10f);
			return Outcome.done("fed you");
		});

		EffectRegistry.simple("xp", GIFT, Tier.HELPFUL, "Give XP levels (levels=N, default 5)", c -> {
			int lv = Math.max(1, Math.min(30, c.cmd.getInt("levels", c.cmd.getInt("amount", 5))));
			c.player.giveExperienceLevels(lv);
			return Outcome.done("gave " + lv + " XP levels");
		});

		// buff: effect=<id> (from the buff list) seconds=N level=1-3; random buff if none named
		EffectRegistry.add(new Effect("buff", GIFT, Tier.HELPFUL, "Good potion effect (effect=speed|... seconds=N level=1-3)", false,
			c -> {
				String name = c.cmd.get("effect", c.cmd.get("buff"));
				if (name == null) name = BUFFS.get(c.random.nextInt(BUFFS.size()));
				name = name.toLowerCase(Locale.ROOT).replace("minecraft:", "");
				if (!BUFFS.contains(name)) return "effect_not_allowed";
				Holder<MobEffect> h = mobEffect(name);
				if (h == null) return "unknown_effect";
				c.target = h;
				return null;
			},
			c -> Tier.HELPFUL,
			c -> applyEffect(c, 30)));

		EffectRegistry.add(new Effect("pet", GIFT, Tier.HELPFUL, "A tamed pet named after the viewer (mob=wolf|cat|parrot)", false,
			c -> {
				String mob = c.cmd.get("mob", "wolf").toLowerCase(Locale.ROOT).replace("minecraft:", "");
				EntityType<?> type = switch (mob) {
					case "cat" -> dev.chatlink.compat.Compat.<net.minecraft.world.entity.Entity>entity("cat");
					case "parrot" -> dev.chatlink.compat.Compat.<net.minecraft.world.entity.Entity>entity("parrot");
					case "wolf", "dog" -> dev.chatlink.compat.Compat.<net.minecraft.world.entity.Entity>entity("wolf");
					default -> null;
				};
				if (type == null) return "unknown_pet";
				c.target = type;
				return null;
			},
			c -> Tier.HELPFUL,
			c -> {
				EntityType<?> type = (EntityType<?>) c.target;
				var spawned = ChatMobs.spawn(c, type, 1, ChatMobs.TAG_GIFT, false);
				if (spawned.isEmpty()) return Outcome.fail("spawn_failed");
				if (spawned.getFirst() instanceof TamableAnimal pet) pet.tame(c.player);
				spawned.getFirst().setCustomName(Component.literal(c.viewer));
				return Outcome.done("gave you a pet " + type.getDescription().getString());
			}));

		EffectRegistry.simple("golem", GIFT, Tier.HELPFUL, "An iron golem bodyguard named after the viewer", c -> {
			var spawned = ChatMobs.spawn(c, dev.chatlink.compat.Compat.<net.minecraft.world.entity.animal.golem.IronGolem>entity("iron_golem"), 1, ChatMobs.TAG_GIFT, false);
			if (spawned.isEmpty()) return Outcome.fail("spawn_failed");
			IronGolem g = spawned.getFirst();
			g.setPlayerCreated(true);
			g.setCustomName(Component.literal(c.viewer));
			return Outcome.done("sent an iron golem bodyguard");
		});

		EffectRegistry.simple("repair_tool", GIFT, Tier.HELPFUL, "Repair the held item (or the most damaged one)", c -> {
			ItemStack s = c.player.getMainHandItem();
			if (!s.isDamageableItem() || s.getDamageValue() == 0) {
				s = ItemStack.EMPTY;
				for (int i = 0; i < c.player.getInventory().getContainerSize(); i++) {
					ItemStack it = c.player.getInventory().getItem(i);
					if (it.isDamageableItem() && it.getDamageValue() > (s.isEmpty() ? 0 : s.getDamageValue())) s = it;
				}
			}
			if (s.isEmpty()) return Outcome.fail("nothing_to_repair");
			s.setDamageValue(0);
			return Outcome.done("repaired your " + s.getHoverName().getString());
		});
	}

	static Holder<MobEffect> mobEffect(String name) {
		Identifier id = Identifier.tryParse(name.contains(":") ? name : "minecraft:" + name);
		if (id == null) return null;
		return BuiltInRegistries.MOB_EFFECT.get(id).map(r -> (Holder<MobEffect>) r).orElse(null);
	}

	@SuppressWarnings("unchecked")
	static Outcome applyEffect(EffectContext c, int defaultSeconds) {
		Holder<MobEffect> h = (Holder<MobEffect>) c.target;
		int secs = c.seconds(defaultSeconds);
		int amp = Math.max(0, Math.min(2, c.cmd.getInt("level", 1) - 1));
		c.player.addEffect(new MobEffectInstance(h, secs * 20, amp));
		String name = h.value().getDisplayName().getString();
		return Outcome.timed(name + (amp > 0 ? " " + (amp + 1) : "") + " for " + secs + "s", secs);
	}
}
