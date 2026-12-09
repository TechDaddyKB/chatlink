package dev.chatlink;

import com.mojang.brigadier.CommandDispatcher;
import dev.chatlink.server.ChatLinkServer;
import dev.chatlink.server.command.ChatLinkCommand;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Everything ChatLink needs to hear about from the game. Each loader (Fabric, NeoForge, Forge)
 * calls these from its own events; nothing in here depends on a loader.
 */
public final class ChatLinkHooks {
	private static final java.util.List<Runnable> LATER = new java.util.ArrayList<>();

	private ChatLinkHooks() {
	}

	public static void serverStarted(MinecraftServer server) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		if (rt == null) return;
		if (server.isDedicatedServer()) {
			ChatLink.LOG.warn("ChatLink works in single-player only; dedicated servers are not supported yet.");
			return;
		}
		// hello, capabilities and the full snapshot go out when the player joins (ChatLinkServer.onJoin).
		rt.setActive(new ChatLinkServer(server, rt));
	}

	public static void serverStopping(MinecraftServer server) {
		ChatLinkServer s = ChatLink.active(server);
		if (s == null) return;
		s.close();
		ChatLinkRuntime.get().setActive(null);
	}

	public static void beforeSave(MinecraftServer server) {
		ChatLinkServer s = ChatLink.active(server);
		if (s != null) s.save();
	}

	public static void serverTick(MinecraftServer server) {
		ChatLinkServer s = ChatLink.active(server);
		if (s == null) return;
		java.util.List<Runnable> later;
		synchronized (LATER) {
			later = new java.util.ArrayList<>(LATER);
			LATER.clear();
		}
		later.forEach(Runnable::run);
		s.tick();
	}

	public static void playerJoined(ServerPlayer p) {
		ChatLinkServer s = of(p);
		if (s != null) s.onJoin(p);
	}

	/** For join events that fire before the player is in the player list: handled at the end of this tick. */
	public static void playerJoinedLater(ServerPlayer p) {
		synchronized (LATER) {
			LATER.add(() -> playerJoined(p));
		}
	}

	/** An advancement was earned (from a loader event where the advancement mixin is not used). */
	public static void advancementEarned(ServerPlayer p, net.minecraft.advancements.AdvancementHolder advancement) {
		ChatLinkServer s = of(p);
		if (s != null) s.onAdvancement(p, advancement);
	}

	/** After a respawn. {@code alive} is true when leaving the End, which is not a death. */
	public static void playerRespawned(ServerPlayer newPlayer, boolean alive) {
		if (alive) return;
		ChatLinkServer s = of(newPlayer);
		if (s != null) s.revive.afterRespawn(newPlayer);
	}

	/** Before a player dies. Returns false to cancel the death (revive in place). */
	public static boolean allowDeath(ServerPlayer p, DamageSource source) {
		ChatLinkServer s = of(p);
		if (s == null || !s.isTracked(p) || !s.revive.cancelDeath(p)) return true;
		s.onDeath(p, source, true);
		return false;
	}

	/** Before damage is applied. Returns false to cancel it (invulnerable after a revive). */
	public static boolean allowDamage(LivingEntity entity, DamageSource source) {
		ChatLinkServer s = ChatLink.active(entity.level().getServer());
		return s == null || !s.isTracked(entity) || !s.revive.invulnerable();
	}

	/**
	 * For loaders whose damage event fires before health changes (Forge): runs afterDamage at the
	 * end of this tick, when the entity's health already reflects the hit.
	 */
	public static void afterDamageLater(LivingEntity entity, DamageSource source, float taken) {
		synchronized (LATER) {
			LATER.add(() -> afterDamage(entity, source, taken));
		}
	}

	public static void afterDamage(LivingEntity entity, DamageSource source, float taken) {
		ChatLinkServer s = ChatLink.active(entity.level().getServer());
		if (s != null) s.onDamaged(entity, source, taken);
	}

	/** After any living entity died (player deaths are recorded, kills are credited). */
	public static void afterDeath(LivingEntity entity, DamageSource source) {
		ChatLinkServer s = ChatLink.active(entity.level().getServer());
		if (s == null) return;
		if (s.isTracked(entity)) s.onDeath((ServerPlayer) entity, source, false);
		else if (source.getEntity() != null) s.onKilledOther(source.getEntity(), entity);
	}

	public static void changedDimension(ServerPlayer p) {
		ChatLinkServer s = of(p);
		if (s != null) s.onDimensionChange(p);
	}

	public static void stoppedSleeping(LivingEntity entity) {
		ChatLinkServer s = ChatLink.active(entity.level().getServer());
		if (s != null) s.onWake(entity);
	}

	public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		ChatLinkCommand.register(dispatcher);
	}

	private static ChatLinkServer of(Entity e) {
		return ChatLink.active(e.level().getServer());
	}
}
