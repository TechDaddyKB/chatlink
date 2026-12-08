package dev.chatlink.server.effect;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static dev.chatlink.server.effect.Effect.Category.INVENTORY;

/** Inventory mischief. Armor and the off-hand are never touched except by swap_hands. */
final class InventoryEffects {
	private static final int MAIN_SLOTS = 36;

	private InventoryEffects() {
	}

	static void register() {
		EffectRegistry.simple("shuffle_hotbar", INVENTORY, Tier.ANNOYING, "Shuffle the hotbar", c -> {
			shuffle(c, 0, Inventory.SELECTION_SIZE);
			return Outcome.done("shuffled your hotbar");
		});

		EffectRegistry.simple("shuffle_inventory", INVENTORY, Tier.ANNOYING, "Shuffle the whole inventory", c -> {
			shuffle(c, 0, MAIN_SLOTS);
			return Outcome.done("shuffled your inventory");
		});

		EffectRegistry.simple("drop_held", INVENTORY, Tier.ANNOYING, "Throw the held item", c -> {
			Inventory inv = c.player.getInventory();
			int slot = inv.getSelectedSlot();
			ItemStack s = inv.getItem(slot);
			if (s.isEmpty()) return Outcome.fail("nothing_held");
			inv.setItem(slot, ItemStack.EMPTY);
			Vec3 look = c.player.getLookAngle();
			Items2.drop(c.player, s, new Vec3(look.x * 0.5, 0.3, look.z * 0.5));
			return Outcome.done("made you drop " + Items2.describe(s));
		});

		EffectRegistry.simple("swap_hands", INVENTORY, Tier.HARMLESS, "Swap main hand and off-hand", c -> {
			Inventory inv = c.player.getInventory();
			int slot = inv.getSelectedSlot();
			ItemStack main = inv.getItem(slot);
			ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
			inv.setItem(slot, off);
			inv.setItem(Inventory.SLOT_OFFHAND, main);
			return Outcome.done("swapped your hands");
		});

		EffectRegistry.simple("junk_fill", INVENTORY, Tier.ANNOYING, "Fill empty slots with junk (count=max slots)", c -> {
			if (c.cfg.giftJunk.isEmpty()) return Outcome.fail("gift_list_empty");
			Inventory inv = c.player.getInventory();
			int limit = c.cmd.getInt("count", MAIN_SLOTS);
			int filled = 0;
			for (int i = 0; i < MAIN_SLOTS && filled < limit; i++) {
				if (!inv.getItem(i).isEmpty()) continue;
				ItemStack junk = Items2.parse(c.cfg.giftJunk.get(c.random.nextInt(c.cfg.giftJunk.size())));
				if (junk == null) continue;
				junk.setCount(Math.min(junk.getCount(), junk.getMaxStackSize()));
				inv.setItem(i, junk);
				filled++;
			}
			if (filled == 0) return Outcome.fail("inventory_full");
			return Outcome.done("filled " + filled + " slots with junk");
		});

		EffectRegistry.simple("rename_item", INVENTORY, Tier.HARMLESS, "Rename the held item (msg = new name)", c -> {
			ItemStack s = c.player.getMainHandItem();
			if (s.isEmpty()) return Outcome.fail("nothing_held");
			String name = EffectContext.cleanText(c.cmd.get("name", c.cmd.msg()), 40);
			if (name.isEmpty()) name = c.viewer + " was here";
			s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
			return Outcome.done("renamed your item to \"" + name + "\"");
		});

		EffectRegistry.simple("damage_tool", INVENTORY, Tier.ANNOYING, "Wear down the held tool (amount=percent, never breaks it)", c -> {
			ItemStack s = c.player.getMainHandItem();
			if (!s.isDamageableItem()) return Outcome.fail("nothing_damageable");
			int pct = Math.max(1, Math.min(90, c.cmd.getInt("amount", 25)));
			int max = s.getMaxDamage();
			int dmg = Math.min(max - 1, s.getDamageValue() + max * pct / 100);
			s.setDamageValue(dmg);
			return Outcome.done("wore down your " + s.getHoverName().getString() + " by " + pct + "%");
		});

		EffectRegistry.simple("steal_item", INVENTORY, Tier.DANGEROUS, "Take away one random stack (never armor, off-hand or totems)", c -> {
			Inventory inv = c.player.getInventory();
			List<Integer> slots = new ArrayList<>();
			for (int i = 0; i < MAIN_SLOTS; i++) {
				ItemStack s = inv.getItem(i);
				if (!s.isEmpty() && !s.is(Items.TOTEM_OF_UNDYING)) slots.add(i);
			}
			if (slots.isEmpty()) return Outcome.fail("nothing_to_steal");
			int slot = slots.get(c.random.nextInt(slots.size()));
			ItemStack s = inv.getItem(slot);
			inv.setItem(slot, ItemStack.EMPTY);
			return Outcome.done("stole " + Items2.describe(s));
		});

		EffectRegistry.simple("hotbar_lock", INVENTORY, Tier.ANNOYING, "Lock the selected hotbar slot (seconds=N)", c -> {
			int secs = c.seconds(15);
			if (!c.client.trick("hotbar_lock", secs)) return Outcome.fail("no_client");
			return Outcome.timed("locked your hotbar for " + secs + "s", secs);
		});
	}

	private static void shuffle(EffectContext c, int from, int to) {
		Inventory inv = c.player.getInventory();
		List<ItemStack> items = new ArrayList<>();
		for (int i = from; i < to; i++) items.add(inv.getItem(i));
		Collections.shuffle(items, new java.util.Random(c.random.nextLong()));
		for (int i = from; i < to; i++) inv.setItem(i, items.get(i - from));
	}
}
