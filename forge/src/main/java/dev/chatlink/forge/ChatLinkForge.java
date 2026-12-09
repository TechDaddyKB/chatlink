package dev.chatlink.forge;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
//? if >=1.21.6 {
import net.minecraftforge.eventbus.api.listener.Priority;
//?}
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

//? if >=1.21.6 {
/** Forge: game events → ChatLinkHooks. */
@Mod(ChatLink.MOD_ID)
public final class ChatLinkForge {
	public ChatLinkForge(FMLJavaModLoadingContext context) {
		ServerStartedEvent.BUS.addListener(e -> ChatLinkHooks.serverStarted(e.getServer()));
		ServerStoppingEvent.BUS.addListener(e -> ChatLinkHooks.serverStopping(e.getServer()));
		LevelEvent.Save.BUS.addListener(e -> {
			// Once per save, not once per dimension.
			if (e.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()) ChatLinkHooks.beforeSave(level.getServer());
		});
		//? if >=1.21.9 {
		TickEvent.ServerTickEvent.Post.BUS.addListener(e -> ChatLinkHooks.serverTick(e.server()));
		//?} else {
		//: TickEvent.ServerTickEvent.Post.BUS.addListener(e -> ChatLinkHooks.serverTick(e.getServer()));
		//?}

		PlayerEvent.PlayerLoggedInEvent.BUS.addListener(e -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerJoined(p);
		});
		PlayerEvent.PlayerRespawnEvent.BUS.addListener(e -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerRespawned(p, e.isEndConquered());
		});
		// Revive in place: returning true cancels the death. Runs first.
		LivingDeathEvent.BUS.addListener(Priority.HIGHEST, e -> e.getEntity() instanceof ServerPlayer p && !ChatLinkHooks.allowDeath(p, e.getSource()));
		// Runs last, and only if nobody cancelled the death.
		LivingDeathEvent.BUS.addListener(Priority.LOWEST, e -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDeath(e.getEntity(), e.getSource());
		});
		LivingAttackEvent.BUS.addListener(e -> !e.getEntity().level().isClientSide() && !ChatLinkHooks.allowDamage(e.getEntity(), e.getSource()));
		LivingDamageEvent.BUS.addListener(Priority.LOWEST, e -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamageLater(e.getEntity(), e.getSource(), e.getAmount());
		});
		PlayerEvent.PlayerChangedDimensionEvent.BUS.addListener(e -> {
			if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.changedDimension(p);
		});
		PlayerWakeUpEvent.BUS.addListener(e -> {
			if (!e.getEntity().level().isClientSide()) ChatLinkHooks.stoppedSleeping(e.getEntity());
		});
		RegisterCommandsEvent.BUS.addListener(e -> ChatLinkHooks.registerCommands(e.getDispatcher()));

		if (FMLEnvironment.dist == Dist.CLIENT) ChatLinkForgeClient.init(context);
		ChatLink.LOG.info("ChatLink loaded (Forge)");
	}
}
//?} else {
//: /** Forge: game events → ChatLinkHooks. */
//: @Mod(ChatLink.MOD_ID)
//: public final class ChatLinkForge {
	//: public ChatLinkForge() {
		//: var context = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get();
		//: var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
		//: bus.addListener((ServerStartedEvent e) -> ChatLinkHooks.serverStarted(e.getServer()));
		//: bus.addListener((ServerStoppingEvent e) -> ChatLinkHooks.serverStopping(e.getServer()));
		//: bus.addListener((LevelEvent.Save e) -> {
			//: // Once per save, not once per dimension.
			//: if (e.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()) ChatLinkHooks.beforeSave(level.getServer());
		//: });
		//: bus.addListener((TickEvent.ServerTickEvent e) -> {
			//: if (e.phase == TickEvent.Phase.END) ChatLinkHooks.serverTick(e.getServer());
		//: });

		//: bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
			//: if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerJoined(p);
		//: });
		//: bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
			//: if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.playerRespawned(p, e.isEndConquered());
		//: });
		//: // Revive in place cancels the death; listen early so it happens before others react.
		//: bus.addListener(net.minecraftforge.eventbus.api.EventPriority.HIGHEST, (LivingDeathEvent e) -> {
			//: if (e.getEntity() instanceof ServerPlayer p && !ChatLinkHooks.allowDeath(p, e.getSource())) e.setCanceled(true);
		//: });
		//: bus.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, (LivingDeathEvent e) -> {
			//: if (!e.isCanceled() && !e.getEntity().level().isClientSide()) ChatLinkHooks.afterDeath(e.getEntity(), e.getSource());
		//: });
		//: bus.addListener((LivingAttackEvent e) -> {
			//: if (!e.getEntity().level().isClientSide() && !ChatLinkHooks.allowDamage(e.getEntity(), e.getSource())) e.setCanceled(true);
		//: });
		//: bus.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, (LivingDamageEvent e) -> {
			//: if (!e.getEntity().level().isClientSide()) ChatLinkHooks.afterDamageLater(e.getEntity(), e.getSource(), e.getAmount());
		//: });
		//: bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
			//: if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.changedDimension(p);
		//: });
		//: bus.addListener((PlayerWakeUpEvent e) -> {
			//: if (!e.getEntity().level().isClientSide()) ChatLinkHooks.stoppedSleeping(e.getEntity());
		//: });
		//: bus.addListener((RegisterCommandsEvent e) -> ChatLinkHooks.registerCommands(e.getDispatcher()));
		//? if <1.20.6 {
		//: // No mixins on SRG-era Forge: advancements come from its event.
		//: bus.addListener((net.minecraftforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent e) -> {
			//: if (e.getEntity() instanceof ServerPlayer p) ChatLinkHooks.advancementEarned(p, e.getAdvancement());
		//: });
		//?}

		//: if (FMLEnvironment.dist == Dist.CLIENT) ChatLinkForgeClient.init(context);
		//: ChatLink.LOG.info("ChatLink loaded (Forge)");
	//: }
//: }
//?}
