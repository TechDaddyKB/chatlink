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
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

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
		//? if >=1.20.5 {
		bus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> ChatLinkHooks.serverTick(e.getServer()));
		//?} else {
		//: bus.addListener((net.neoforged.neoforge.event.TickEvent.ServerTickEvent e) -> {
			//: if (e.phase == net.neoforged.neoforge.event.TickEvent.Phase.END) ChatLinkHooks.serverTick(e.getServer());
		//: });
		//?}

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
		//? if >=1.21 {
		bus.addListener((net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
			if (!e.getEntity().level().isClientSide() && !ChatLinkHooks.allowDamage(e.getEntity(), e.getSource())) e.setCanceled(true);
		});
		bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) -> {
			//? if >=26.1.2 {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamage(e.getEntity(), e.getSource(), e.getInflictedDamage());
			//?} else {
			//: if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamage(e.getEntity(), e.getSource(), e.getNewDamage());
			//?}
		});
		//?} else {
		//: bus.addListener((net.neoforged.neoforge.event.entity.living.LivingAttackEvent e) -> {
			//: if (!e.getEntity().level().isClientSide() && !ChatLinkHooks.allowDamage(e.getEntity(), e.getSource())) e.setCanceled(true);
		//: });
		//: bus.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDamageEvent e) -> {
			//: if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamageLater(e.getEntity(), e.getSource(), e.getAmount());
		//: });
		//?}
		bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.changedDimension(p);
		});
		bus.addListener((PlayerWakeUpEvent e) -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.stoppedSleeping(e.getEntity());
		});
		bus.addListener((RegisterCommandsEvent e) -> ChatLinkHooks.registerCommands(e.getDispatcher()));
		//? if <1.20.5 {
		//: // No client-only @Mod entry point before NeoForge 20.5.
		//: if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) new ChatLinkNeoForgeClient(modBus, container);
		//?}
		ChatLink.LOG.info("ChatLink loaded (NeoForge)");
	}
}
