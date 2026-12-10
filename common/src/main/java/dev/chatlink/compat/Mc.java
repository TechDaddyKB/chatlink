package dev.chatlink.compat;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

import java.util.Set;

//? if >=26.1 {
import net.minecraft.world.clock.WorldClocks;
//?}

/**
 * Game calls whose names or shapes changed between Minecraft versions. The //? blocks are
 * switched per version at build time (see build-logic VersionBlocks); the code outside this class
 * calls these helpers so it stays the same on every version.
 */
public final class Mc {
	private Mc() {
	}

	/** A namespaced id, e.g. minecraft:wolf. */
	public static Identifier id(String namespace, String path) {
		//? if >=1.21 {
		return Identifier.fromNamespaceAndPath(namespace, path);
		//?} else {
		//: return new Identifier(namespace, path);
		//?}
	}

	/** The selected hotbar slot. */
	public static int selectedSlot(net.minecraft.world.entity.player.Inventory inv) {
		//? if >=1.21.5 {
		return inv.getSelectedSlot();
		//?} else {
		//: return inv.selected;
		//?}
	}

	public static void setSelectedSlot(net.minecraft.world.entity.player.Inventory inv, int slot) {
		//? if >=1.21.5 {
		inv.setSelectedSlot(slot);
		//?} else {
		//: inv.selected = slot;
		//?}
	}

	/** A registry entry by id, or null/default as the registry gives it. */
	public static <T> T byId(net.minecraft.core.Registry<T> registry, Identifier id) {
		//? if >=1.21.2 {
		return registry.getValue(id);
		//?} else {
		//: return registry.get(id);
		//?}
	}

	/** A registry entry's holder by id. */
	public static <T> java.util.Optional<net.minecraft.core.Holder<T>> holder(net.minecraft.core.Registry<T> registry, Identifier id) {
		//? if >=1.21.2 {
		return registry.get(id).map(h -> (net.minecraft.core.Holder<T>) h);
		//?} else {
		//: return registry.getHolder(net.minecraft.resources.ResourceKey.create(registry.key(), id)).map(h -> (net.minecraft.core.Holder<T>) h);
		//?}
	}

	/** A new entity of this type in the level (not added yet), or null. */
	public static <T extends Entity> T create(net.minecraft.world.entity.EntityType<T> type, net.minecraft.world.level.Level level) {
		//? if >=1.21.2 {
		return type.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		//?} else {
		//: return type.create(level);
		//?}
	}

	/**
	 * Moves the player to their respawn point (bed or anchor if still valid, else world spawn).
	 * Returns the player object afterwards (it can change when the dimension changes).
	 */
	public static net.minecraft.server.level.ServerPlayer toRespawnPoint(net.minecraft.server.level.ServerPlayer p) {
		//? if >=1.21.2 {
		var back = p.findRespawnPositionAndUseSpawnBlock(false, net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING);
		var moved = p.teleport(back);
		return moved != null ? moved : p;
		//?} elif >=1.21 {
		//: var back = p.findRespawnPositionAndUseSpawnBlock(false, net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
		//: var moved = p.changeDimension(back);
		//: return moved instanceof net.minecraft.server.level.ServerPlayer sp ? sp : p;
		//?} else {
		//: var server = p.getServer();
		//: var level = server.getLevel(p.getRespawnDimension());
		//: var pos = p.getRespawnPosition();
		//: java.util.Optional<net.minecraft.world.phys.Vec3> at = level != null && pos != null
			//: ? net.minecraft.world.entity.player.Player.findRespawnPositionAndUseSpawnBlock(level, pos, p.getRespawnAngle(), p.isRespawnForced(), false)
			//: : java.util.Optional.empty();
		//: if (at.isEmpty()) {
			//: level = server.overworld();
			//: at = java.util.Optional.of(net.minecraft.world.phys.Vec3.atBottomCenterOf(level.getSharedSpawnPos()));
		//: }
		//: p.teleportTo(level, at.get().x, at.get().y, at.get().z, p.getYRot(), p.getXRot());
		//: return p;
		//?}
	}

	/** Whether the item is food. */
	public static boolean isFood(net.minecraft.world.item.Item item) {
		//? if >=1.20.5 {
		return item.components().has(net.minecraft.core.component.DataComponents.FOOD);
		//?} else {
		//: return item.isEdible();
		//?}
	}

	/** Gives the stack a custom name (as an anvil would). */
	public static void setName(net.minecraft.world.item.ItemStack stack, net.minecraft.network.chat.Component name) {
		//? if >=1.20.5 {
		stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
		//?} else {
		//: stack.setHoverName(name);
		//?}
	}

	/** Replaces the stack's lore lines. */
	public static void setLore(net.minecraft.world.item.ItemStack stack, java.util.List<net.minecraft.network.chat.Component> lines) {
		//? if >=1.20.5 {
		stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lines));
		//?} else {
		//: var list = new net.minecraft.nbt.ListTag();
		//: for (var line : lines) list.add(net.minecraft.nbt.StringTag.valueOf(net.minecraft.network.chat.Component.Serializer.toJson(line)));
		//: stack.getOrCreateTagElement("display").put("Lore", list);
		//?}
	}

	/** A potion effect instance; the effect is a Holder from 1.20.5 on. */
	public static net.minecraft.world.effect.MobEffectInstance effect(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int amplifier) {
		//? if >=1.20.5 {
		return new net.minecraft.world.effect.MobEffectInstance(effect, ticks, amplifier);
		//?} else {
		//: return new net.minecraft.world.effect.MobEffectInstance(effect.value(), ticks, amplifier);
		//?}
	}

	/** Whether the game is paused (single-player pause menu). */
	public static boolean isPaused(MinecraftServer server) {
		//? if >=1.20.3 {
		return server.isPaused();
		//?} else {
		//: var rt = dev.chatlink.ChatLinkRuntime.get();
		//: return rt != null && rt.bridge().gamePaused();
		//?}
	}

	/** Overworld time of day, counting up across days. */
	public static long dayTime(MinecraftServer server) {
		//? if >=26.1 {
		return server.overworld().getOverworldClockTime();
		//?} else {
		//: return server.overworld().getDayTime();
		//?}
	}

	/** Sets the overworld clock to the given total ticks; false if the clock is missing. */
	public static boolean setDayTime(MinecraftServer server, long ticks) {
		//? if >=26.1 {
		var holder = server.registryAccess().get(WorldClocks.OVERWORLD);
		if (holder.isEmpty()) return false;
		server.clockManager().setTotalTicks(holder.get(), ticks);
		//?} else {
		//: for (var level : server.getAllLevels()) level.setDayTime(ticks);
		//?}
		return true;
	}

	/** Clear for clearTicks, or rain/thunder for rainTicks. */
	public static void setWeather(MinecraftServer server, int clearTicks, int rainTicks, boolean rain, boolean thunder) {
		//? if >=26.1 {
		server.setWeatherParameters(clearTicks, rainTicks, rain, thunder);
		//?} else {
		//: server.overworld().setWeatherParameters(clearTicks, rainTicks, rain, thunder);
		//?}
	}

	/** True when a player owns this entity: a tamed wolf, cat, parrot, horse, llama, nautilus… */
	public static boolean hasOwner(Entity e) {
		if (!(e instanceof net.minecraft.world.entity.OwnableEntity o)) return false;
		//? if >=1.21.5 {
		return o.getOwnerReference() != null;
		//?} else {
		//: return o.getOwnerUUID() != null;
		//?}
	}

	/** The entity's scoreboard tags (the ones /tag adds). */
	public static Set<String> tags(Entity e) {
		//? if >=26.1 {
		return e.entityTags();
		//?} else {
		//: return e.getTags();
		//?}
	}
}
