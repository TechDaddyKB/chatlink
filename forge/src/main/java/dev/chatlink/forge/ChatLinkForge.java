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
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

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
		TickEvent.ServerTickEvent.Post.BUS.addListener(e -> ChatLinkHooks.serverTick(e.server()));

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
