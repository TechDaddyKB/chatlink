package dev.chatlink.fabric;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkHooks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
//? if >=26.1 {
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
//?} else {
//: import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
//?}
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
		//? if >=1.20.5 {
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> ChatLinkHooks.beforeSave(server));
		//?} else {
		//: // No save event in this Fabric API: save alongside vanilla's 5-minute autosave.
		//: ServerTickEvents.END_SERVER_TICK.register(server -> {
			//: if (server.getTickCount() % 6000 == 0) ChatLinkHooks.beforeSave(server);
		//: });
		//?}
		ServerTickEvents.END_SERVER_TICK.register(ChatLinkHooks::serverTick);

		//? if >=1.21.5 {
		ServerPlayerEvents.JOIN.register(ChatLinkHooks::playerJoined);
		//?} else {
		//: // Fires before the player is in the player list: run once the join has finished.
		//: net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ChatLinkHooks.playerJoinedLater(handler.player));
		//?}
		ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> ChatLinkHooks.playerRespawned(newP, alive));
		ServerPlayerEvents.ALLOW_DEATH.register((p, source, amount) -> ChatLinkHooks.allowDeath(p, source));
		//? if >=1.21.2 {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> ChatLinkHooks.allowDamage(entity, source));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> ChatLinkHooks.afterDamage(entity, source, taken));
		//?} else {
		//: // No after-damage event in this Fabric API: read the result at the end of the tick.
		//: ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			//: boolean allow = ChatLinkHooks.allowDamage(entity, source);
			//: if (allow) ChatLinkHooks.afterDamageLater(entity, source, amount);
			//: return allow;
		//: });
		//?}
		ServerLivingEntityEvents.AFTER_DEATH.register(ChatLinkHooks::afterDeath);
		//? if >=26.1 {
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p, from, to) -> ChatLinkHooks.changedDimension(p));
		//?} else {
		//: ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> ChatLinkHooks.changedDimension(p));
		//?}
		EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> ChatLinkHooks.stoppedSleeping(entity));

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ChatLinkHooks.registerCommands(dispatcher));
		ChatLink.LOG.info("ChatLink loaded (Fabric)");
	}
}
