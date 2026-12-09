package dev.chatlink;

import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.ClientBridge;
import dev.chatlink.core.EffectQueue;
import dev.chatlink.core.protocol.Command;
import dev.chatlink.core.protocol.Msg;
import dev.chatlink.core.protocol.TolerantParser;
import dev.chatlink.core.transport.Transport;
import dev.chatlink.core.transport.WsTransport;
import dev.chatlink.server.ChatLinkServer;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectRegistry;
import dev.chatlink.server.effect.MobTier;
import dev.chatlink.server.effect.Tier;
import dev.chatlink.server.stats.GlobalProfile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Lives for the whole game session: owns the settings, the Cuebot connection, the bits queue and
 * the lifetime profile, and hands work to the open world's {@link ChatLinkServer} when there is one.
 */
public final class ChatLinkRuntime implements Transport.Listener {
	/** One countdown shown on the HUD; {@code endTick} is in server ticks. */
	public record Timer(String label, long endTick) {
	}

	private static volatile ChatLinkRuntime instance;

	public final Path dir;
	public final String modVersion;
	public final ChatLinkConfig config;
	public final EffectQueue queue;
	public final GlobalProfile profile;
	public final Transport transport;
	private final ScheduledExecutorService pump = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "ChatLink-Pump");
		t.setDaemon(true);
		return t;
	});

	private volatile ChatLinkServer active;
	private volatile ClientBridge bridge = ClientBridge.NONE;
	private volatile boolean panicPaused;
	private String lastUrl;

	// HUD state, written on the server thread
	public volatile int waitingCount;
	public volatile List<Timer> timers = List.of();
	public volatile long serverTick;

	private ChatLinkRuntime(Path dir, String modVersion) {
		this.dir = dir;
		this.modVersion = modVersion;
		this.config = ChatLinkConfig.load(dir.resolve("chatlink.json"));
		this.queue = new EffectQueue(dir.resolve("queue.json"));
		this.profile = GlobalProfile.load(dir.resolve("profile.json"));
		this.transport = new WsTransport(() -> config.serverUrl, () -> config.reconnectSeconds, this);
		this.lastUrl = config.serverUrl;
	}

	/** Called once from the client entrypoint (and, in v2, from a dedicated-server entrypoint). */
	public static synchronized ChatLinkRuntime start(Path dir, String modVersion) {
		if (instance == null) {
			instance = new ChatLinkRuntime(dir, modVersion);
			// The automated game test points the mod at its own mock before connecting.
			if (instance.config.connectionEnabled && !Boolean.getBoolean("chatlink.noAutoConnect")) instance.transport.start();
			// Keeps deadlines moving while the single-player game is paused (server ticks stop then).
			instance.pump.scheduleAtFixedRate(instance::pumpWallClock, 1, 1, TimeUnit.SECONDS);
			if (instance.queue.size() > 0) ChatLink.LOG.info("ChatLink: {} bits effects still queued from last time", instance.queue.size());
		}
		return instance;
	}

	public static ChatLinkRuntime get() {
		return instance;
	}

	// ---------------------------------------------------------------- world and client hooks

	public ChatLinkServer active() {
		return active;
	}

	public void setActive(ChatLinkServer s) {
		this.active = s;
		if (s == null) {
			waitingCount = 0;
			timers = List.of();
		}
	}

	public ClientBridge bridge() {
		return bridge;
	}

	public void setBridge(ClientBridge b) {
		this.bridge = b == null ? ClientBridge.NONE : b;
	}

	/** Runs on the open world's server thread; does nothing without a world. */
	public void onServer(Consumer<ChatLinkServer> action) {
		ChatLinkServer s = active;
		if (s != null) s.server.execute(() -> {
			if (active == s) action.accept(s);
		});
	}

	public boolean panicPaused() {
		return panicPaused;
	}

	public void setPanic(boolean paused, String by) {
		if (panicPaused == paused) return;
		panicPaused = paused;
		ChatLink.LOG.info("ChatLink: chat effects {} ({})", paused ? "paused" : "resumed", by);
		send(Msg.of("event").put("event", paused ? "paused" : "resumed").put("by", by));
		sendCapabilities();
	}

	/** After the settings screen saved. */
	public void configChanged() {
		config.save();
		if (!config.connectionEnabled) {
			transport.stop();
		} else if (transport.state() == Transport.State.DISABLED) {
			lastUrl = config.serverUrl;
			transport.start();
		} else if (!config.serverUrl.equals(lastUrl)) {
			lastUrl = config.serverUrl;
			transport.reconnectNow();
		}
		sendCapabilities();
	}

	// ---------------------------------------------------------------- outbound

	public boolean send(Msg m) {
		String json = m.json();
		boolean sent = transport.send(json);
		if (ChatLink.LOG.isDebugEnabled()) ChatLink.LOG.debug("ChatLink -> {}{}", sent ? "" : "(not connected) ", json);
		return sent;
	}

	public Msg hello() {
		ChatLinkServer s = active;
		return Msg.of("hello")
			.put("mod", "chatlink")
			.put("mod_version", modVersion)
			.put("in_world", s != null)
			.put("world", s == null ? "" : s.worldName())
			.put("hardcore", s != null && s.server.isHardcore())
			.put("revive_mode", config.reviveMode.name().toLowerCase(java.util.Locale.ROOT));
	}

	public void sendCapabilities() {
		List<String> on = EffectRegistry.enabled(config);
		Msg m = Msg.of("capabilities")
			.put("paused", panicPaused)
			.put("in_world", active != null)
			.put("effects", String.join(",", on))
			.put("effect_count", on.size());
		List<String> tiers = new ArrayList<>();
		for (Tier t : Tier.values()) if (t.allowed(config)) tiers.add(t.key());
		m.put("tiers", String.join(",", tiers));
		List<String> mobTiers = new ArrayList<>();
		for (MobTier t : MobTier.values()) if (t.enabled(config)) mobTiers.add(t.key());
		m.put("mob_tiers", String.join(",", mobTiers));
		m.put("passive_mobs", config.passiveMobsEnabled);
		for (Tier t : Tier.values()) m.put("tier_" + t.key(), t.allowed(config));
		for (MobTier t : MobTier.values()) m.put("mob_" + t.key(), t.enabled(config));
		for (Effect e : EffectRegistry.all()) m.put("fx_" + e.id(), on.contains(e.id()));
		m.put("queue_len", queue.size());
		send(m);
	}

	// ---------------------------------------------------------------- Transport.Listener (transport thread)

	@Override
	public void onConnected() {
		ChatLinkServer s = active;
		if (s != null) {
			s.server.execute(() -> {
				if (active == s) s.onConnected();
			});
		} else {
			send(hello());
			sendCapabilities();
			sendLifetime("connect");
		}
	}

	@Override
	public void onMessage(String text) {
		if (ChatLink.LOG.isDebugEnabled()) ChatLink.LOG.debug("ChatLink <- {}", text);
		ChatLinkServer s = active;
		if (s != null) {
			s.server.execute(() -> {
				if (active == s) s.router.handle(text);
				else handleWithoutWorld(text);
			});
		} else {
			handleWithoutWorld(text);
		}
	}

	@Override
	public void onDisconnected(String reason) {
	}

	/** Commands that arrive while no world is open (title screen, loading). */
	private void handleWithoutWorld(String text) {
		Command cmd = TolerantParser.parse(text);
		if (cmd == null) {
			String why = text.length() > TolerantParser.MAX_LENGTH ? "too_long" : "parse";
			send(Msg.of("error").put("reason", why).put("raw", text.length() > 200 ? text.substring(0, 200) : text));
			return;
		}
		switch (cmd.cmd()) {
			case "ping" -> send(Msg.of("pong").put("reqId", cmd.reqId()).put("in_world", false));
			case "hello" -> send(hello());
			case "capabilities" -> sendCapabilities();
			case "get_all", "stats" -> sendLifetime("request");
			case "get" -> {
				String key = cmd.get("key", "");
				Object v = profile.lifetime().get(key);
				send(Msg.of("stat").put("key", key).put("value", v == null ? "" : v).put("found", v != null).put("reqId", cmd.reqId()).put("in_world", false));
			}
			case "pause" -> setPanic(true, "chat");
			case "resume" -> setPanic(false, "chat");
			default -> {
				Effect e = EffectRegistry.get(cmd.cmd());
				Msg r = Msg.of("result").put("effect", cmd.cmd()).put("viewer", cmd.viewer()).put("rewardId", cmd.rewardId())
					.put("redemptionId", cmd.redemptionId()).put("reqId", cmd.reqId()).put("refundable", cmd.refundable());
				if (e == null) {
					send(r.put("status", "refused").put("reason", "unknown_effect"));
				} else if (cmd.refundable()) {
					send(r.put("status", "refused").put("reason", "no_world"));
				} else {
					queue.add(cmd.raw(), e.id(), cmd.viewer());
					send(r.put("status", "queued").put("reason", "no_world").put("queue_len", queue.size()));
				}
			}
		}
	}

	private void sendLifetime(String why) {
		send(Msg.of("stats").put("scope", "full").put("reason", why).put("in_world", false).putAll(profile.lifetime()));
	}

	private void pumpWallClock() {
		ChatLinkServer s = active;
		if (s != null && dev.chatlink.compat.Mc.isPaused(s.server)) s.server.execute(() -> {
			if (active == s) s.router.expireWaiting();
		});
	}
}
