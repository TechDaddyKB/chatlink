package dev.chatlink.fabric;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkHooks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Fabric (and Quilt): Fabric API events → ChatLinkHooks. */
public final class ChatLinkFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(ChatLinkHooks::serverStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(ChatLinkHooks::serverStopping);
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> ChatLinkHooks.beforeSave(server));
		ServerTickEvents.END_SERVER_TICK.register(ChatLinkHooks::serverTick);

		ServerPlayerEvents.JOIN.register(ChatLinkHooks::playerJoined);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> ChatLinkHooks.playerRespawned(newP, alive));
		ServerPlayerEvents.ALLOW_DEATH.register((p, source, amount) -> ChatLinkHooks.allowDeath(p, source));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> ChatLinkHooks.allowDamage(entity, source));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> ChatLinkHooks.afterDamage(entity, source, taken));
		ServerLivingEntityEvents.AFTER_DEATH.register(ChatLinkHooks::afterDeath);
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p, from, to) -> ChatLinkHooks.changedDimension(p));
		EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> ChatLinkHooks.stoppedSleeping(entity));

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ChatLinkHooks.registerCommands(dispatcher));
		ChatLink.LOG.info("ChatLink loaded (Fabric)");
	}
}
