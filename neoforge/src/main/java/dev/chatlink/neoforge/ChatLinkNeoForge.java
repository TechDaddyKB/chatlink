package dev.chatlink.neoforge;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** NeoForge: game events → ChatLinkHooks. */
@Mod(ChatLink.MOD_ID)
public final class ChatLinkNeoForge {
	public ChatLinkNeoForge(IEventBus modBus, ModContainer container) {
		IEventBus bus = NeoForge.EVENT_BUS;
		bus.addListener((ServerStartedEvent e) -> ChatLinkHooks.serverStarted(e.getServer()));
		bus.addListener((ServerStoppingEvent e) -> ChatLinkHooks.serverStopping(e.getServer()));
		bus.addListener((LevelEvent.Save e) -> {
			// Once per save, not once per dimension.
			if (e.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()) ChatLinkHooks.beforeSave(level.getServer());
		});
		bus.addListener((ServerTickEvent.Post e) -> ChatLinkHooks.serverTick(e.getServer()));

		bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerJoined(p);
		});
		bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerRespawned(p, e.isEndConquered());
		});
		// Revive in place cancels the death; listen early so it happens before others react.
		bus.addListener(EventPriority.HIGHEST, (LivingDeathEvent e) -> {
			if (e.getEntity() instanceof ServerPlayer p && !ChatLinkHooks.allowDeath(p, e.getSource())) e.setCanceled(true);
		});
		bus.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> {
			if (!e.isCanceled() && !e.getEntity().level().isClientSide()) ChatLinkHooks.afterDeath(e.getEntity(), e.getSource());
		});
		bus.addListener((LivingIncomingDamageEvent e) -> {
			if (!e.getEntity().level().isClientSide() && !ChatLinkHooks.allowDamage(e.getEntity(), e.getSource())) e.setCanceled(true);
		});
		bus.addListener((LivingDamageEvent.Post e) -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamage(e.getEntity(), e.getSource(), damageTaken(e));
		});
		bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.changedDimension(p);
		});
		bus.addListener((PlayerWakeUpEvent e) -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.stoppedSleeping(e.getEntity());
		});
		bus.addListener((RegisterCommandsEvent e) -> ChatLinkHooks.registerCommands(e.getDispatcher()));
		ChatLink.LOG.info("ChatLink loaded (NeoForge)");
	}

	/** getInflictedDamage() in stable NeoForge 26.x, getNewDamage() in the 26.1.x betas. */
	private static float damageTaken(LivingDamageEvent.Post e) {
		for (String name : new String[]{"getInflictedDamage", "getNewDamage"}) {
			try {
				return (float) LivingDamageEvent.Post.class.getMethod(name).invoke(e);
			} catch (ReflectiveOperationException ignored) {
			}
		}
		return e.getOriginalDamage();
	}
}
