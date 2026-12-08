package dev.chatlink;

import dev.chatlink.server.ChatLinkServer;
import dev.chatlink.server.command.ChatLinkCommand;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/**
 * Common entrypoint: wires game events to the open world's {@link ChatLinkServer}. The session
 * runtime (connection, settings) is started by the client entrypoint; v1 is single-player only,
 * so on a dedicated server this does nothing yet.
 */
public final class ChatLink implements ModInitializer {
	public static final String MOD_ID = "chatlink";
	public static final Logger LOG = LoggerFactory.getLogger("ChatLink");

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(ChatLink::serverStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> with(server, s -> {
			s.close();
			ChatLinkRuntime.get().setActive(null);
		}));
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> with(server, ChatLinkServer::save));
		ServerTickEvents.END_SERVER_TICK.register(server -> with(server, ChatLinkServer::tick));

		ServerPlayerEvents.JOIN.register(p -> with(p, s -> s.onJoin(p)));
		ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> {
			if (!alive) with(newP, s -> s.revive.afterRespawn(newP));
		});
		ServerPlayerEvents.ALLOW_DEATH.register((p, source, amount) -> {
			ChatLinkServer s = active(p.level().getServer());
			if (s == null || !s.isTracked(p) || !s.revive.cancelDeath(p)) return true;
			s.onDeath(p, source, true);
			return false;
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			ChatLinkServer s = active(entity.level().getServer());
			return s == null || !s.isTracked(entity) || !s.revive.invulnerable();
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			ChatLinkServer s = active(entity.level().getServer());
			if (s != null) s.onDamaged(entity, source, taken);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			ChatLinkServer s = active(entity.level().getServer());
			if (s != null && s.isTracked(entity)) s.onDeath((ServerPlayer) entity, source, false);
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			ChatLinkServer s = active(level.getServer());
			if (s != null) s.onKilledOther(killer, killed);
		});
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((p, from, to) -> with(p, s -> s.onDimensionChange(p)));
		EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
			ChatLinkServer s = active(entity.level().getServer());
			if (s != null) s.onWake(entity);
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> ChatLinkCommand.register(dispatcher));
		LOG.info("ChatLink loaded");
	}

	private static void serverStarted(MinecraftServer server) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		if (rt == null) return;
		if (server.isDedicatedServer()) {
			LOG.warn("ChatLink v1 works in single-player only; dedicated servers are not supported yet.");
			return;
		}
		rt.setActive(new ChatLinkServer(server, rt));
		ChatLinkServer s = rt.active();
		if (rt.transport.state() == dev.chatlink.core.transport.Transport.State.CONNECTED) s.onConnected();
	}

	/** The ChatLink state of this server, or null (another server, or none open). */
	public static ChatLinkServer active(MinecraftServer server) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		if (rt == null || server == null) return null;
		ChatLinkServer s = rt.active();
		return s != null && s.server == server ? s : null;
	}

	private static void with(MinecraftServer server, Consumer<ChatLinkServer> action) {
		ChatLinkServer s = active(server);
		if (s != null) action.accept(s);
	}

	private static void with(ServerPlayer p, Consumer<ChatLinkServer> action) {
		with(p.level().getServer(), action);
	}
}
