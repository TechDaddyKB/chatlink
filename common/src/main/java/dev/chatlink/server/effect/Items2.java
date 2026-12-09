package dev.chatlink.server.effect;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/** Item helpers shared by the gift and inventory effects. */
final class Items2 {
	private Items2() {
	}

	/** Parses "minecraft:bread 8" / "bread 8" / "bread"; null if the item does not exist. */
	static ItemStack parse(String spec) {
		if (spec == null || spec.isBlank()) return null;
		String[] parts = spec.trim().split("\\s+");
		Item item = item(parts[0]);
		if (item == null) return null;
		int count = 1;
		if (parts.length > 1) {
			try {
				count = Integer.parseInt(parts[1]);
			} catch (NumberFormatException ignored) {
			}
		}
		return new ItemStack(item, Math.max(1, Math.min(count, item.getDefaultMaxStackSize() * 4)));
	}

	static Item item(String id) {
		Identifier key = Identifier.tryParse(id.trim().toLowerCase(Locale.ROOT));
		if (key == null) return null;
		Item item = dev.chatlink.compat.Mc.byId(BuiltInRegistries.ITEM, key);
		return item == null || item == Items.AIR ? null : item;
	}

	static boolean listed(List<String> list, Item item) {
		for (String s : list) {
			ItemStack st = parse(s);
			if (st != null && st.getItem() == item) return true;
		}
		return false;
	}

	/** Puts items in the inventory; whatever does not fit drops at the player's feet. */
	static void give(ServerPlayer p, ItemStack stack) {
		int max = stack.getMaxStackSize();
		int left = stack.getCount();
		while (left > 0) {
			ItemStack part = stack.copyWithCount(Math.min(max, left));
			left -= part.getCount();
			if (!p.getInventory().add(part) || !part.isEmpty()) drop(p, part, Vec3.ZERO);
		}
	}

	static ItemEntity drop(ServerPlayer p, ItemStack stack, Vec3 motion) {
		if (stack.isEmpty()) return null;
		ItemEntity e = new ItemEntity(p.level(), p.getX(), p.getEyeY() - 0.3, p.getZ(), stack);
		e.setDeltaMovement(motion);
		e.setPickUpDelay(40);
		p.level().addFreshEntity(e);
		return e;
	}

	static String describe(ItemStack s) {
		Component name = s.getHoverName();
		return (s.getCount() > 1 ? s.getCount() + "× " : "") + name.getString();
	}
}
