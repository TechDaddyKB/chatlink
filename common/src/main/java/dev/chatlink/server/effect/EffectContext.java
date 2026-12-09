package dev.chatlink.server.effect;

import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.ClientBridge;
import dev.chatlink.core.protocol.Command;
import dev.chatlink.server.stats.RunData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

/** Everything an effect needs while it prepares and runs. Server thread only. */
public final class EffectContext {
	public final MinecraftServer server;
	public final ServerPlayer player;
	public final ServerLevel level;
	public final Command cmd;
	public final ChatLinkConfig cfg;
	public final RunData run;
	public final ClientBridge client;
	public final RandomSource random;
	/** Viewer name safe to show (printable, at most 32 characters). */
	public final String viewer;

	/** Filled by {@link Effect#prepare()}; read by tier and run. */
	public Object target;
	public Tier tier;
	public MobTier mobTier;
	public int amount;

	public EffectContext(MinecraftServer server, ServerPlayer player, Command cmd, ChatLinkConfig cfg, RunData run, ClientBridge client) {
		this.server = server;
		this.player = player;
		this.level = (net.minecraft.server.level.ServerLevel) player.level();
		this.cmd = cmd;
		this.cfg = cfg;
		this.run = run;
		this.client = client;
		this.random = level.getRandom();
		this.viewer = displayName(cmd.viewer());
	}

	/** Seconds from {@code seconds=}, else the default, clamped to the configured maximum. */
	public int seconds(int fallback) {
		int s = cmd.getInt("seconds", cmd.getInt("duration", fallback > 0 ? fallback : cfg.defaultEffectSeconds));
		return Math.max(1, Math.min(cfg.maxEffectSeconds, s));
	}

	public int count(int fallback, int max) {
		return Math.max(1, Math.min(max, cmd.getInt("count", cmd.getInt("amount", fallback))));
	}

	public static String displayName(String raw) {
		if (raw == null) return "chat";
		StringBuilder b = new StringBuilder();
		raw.codePoints().filter(cp -> !Character.isISOControl(cp) && cp != '§').limit(32).forEach(b::appendCodePoint);
		String s = b.toString().strip();
		return s.isEmpty() ? "chat" : s;
	}

	/** Text a viewer typed, cleaned for use as an item name or title. */
	public static String cleanText(String raw, int max) {
		if (raw == null) return "";
		StringBuilder b = new StringBuilder();
		raw.codePoints().filter(cp -> !Character.isISOControl(cp) && cp != '§').limit(max).forEach(b::appendCodePoint);
		return b.toString().strip();
	}
}
