package dev.chatlink.server.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.EffectQueue;
import dev.chatlink.core.protocol.Command;
import dev.chatlink.core.protocol.TolerantParser;
import dev.chatlink.core.transport.Transport;
import dev.chatlink.server.ChatLinkServer;
import dev.chatlink.server.effect.ChatMobs;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectRegistry;
import dev.chatlink.server.effect.Outcome;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/**
 * /chatlink status | test &lt;effect&gt; [key=value ...] | queue [fire|clear] | pause | resume | revive |
 * clearmobs | reconnect | stats | effects. Works without cheats: v1 is single-player only.
 */
public final class ChatLinkCommand {
	private ChatLinkCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("chatlink")
			.executes(ChatLinkCommand::status)
			.then(Commands.literal("status").executes(ChatLinkCommand::status))
			.then(Commands.literal("effects").executes(ChatLinkCommand::effects))
			.then(Commands.literal("config").executes(c -> ChatLinkRuntime.get().bridge().openSettings() ? 1 : 0))
			.then(Commands.literal("test").then(testArguments()))
			.then(Commands.literal("queue").executes(ChatLinkCommand::queue)
				.then(Commands.literal("fire").executes(ChatLinkCommand::queueFire))
				.then(Commands.literal("clear").executes(ChatLinkCommand::queueClear)))
			.then(Commands.literal("pause").executes(c -> panic(c, true)))
			.then(Commands.literal("resume").executes(c -> panic(c, false)))
			.then(Commands.literal("revive").executes(ChatLinkCommand::revive))
			.then(Commands.literal("clearmobs").executes(c -> {
				int n = ChatMobs.clear(c.getSource().getServer());
				ok(c, "Removed " + n + " chat mobs.");
				return n;
			}))
			.then(Commands.literal("reconnect").executes(c -> {
				ChatLinkRuntime.get().transport.reconnectNow();
				ok(c, "Reconnecting to " + ChatLinkRuntime.get().config.serverUrl);
				return 1;
			}))
			.then(Commands.literal("stats").executes(ChatLinkCommand::stats)));
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> testArguments() {
		var effect = Commands.argument("effect", dev.chatlink.compat.Compat.textArgument(false));
		if (dev.chatlink.compat.Compat.customSuggestionsAllowed()) {
			effect.suggests((c, b) -> {
				String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
				for (Effect e : EffectRegistry.all()) if (e.id().startsWith(typed)) b.suggest(e.id());
				return b.buildFuture();
			});
		}
		return effect.executes(c -> test(c, ""))
			.then(Commands.argument("args", dev.chatlink.compat.Compat.textArgument(true))
				.executes(c -> test(c, c.getArgument("args", String.class))));
	}

	private static ChatLinkServer server(CommandContext<CommandSourceStack> c) {
		return ChatLink.active(c.getSource().getServer());
	}

	private static void ok(CommandContext<CommandSourceStack> c, String text) {
		c.getSource().sendSuccess(() -> Component.literal("§6[ChatLink]§r " + text), false);
	}

	private static int status(CommandContext<CommandSourceStack> c) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		ChatLinkServer s = server(c);
		Transport.State st = rt.transport.state();
		String conn = switch (st) {
			case CONNECTED -> "§aconnected§r to " + rt.config.serverUrl;
			case CONNECTING -> "§econnecting§r to " + rt.config.serverUrl;
			case RETRYING -> "§cnot connected§r, retrying in " + rt.transport.secondsUntilRetry() + "s (" + rt.config.serverUrl + ")";
			case DISABLED -> "§7connection switched off§r";
		};
		ok(c, "Cuebot: " + conn);
		ok(c, "Chat effects: " + (rt.panicPaused() ? "§cpaused§r" : "§alive§r") + ", " + EffectRegistry.enabled(rt.config).size() + " enabled, revive mode " + rt.config.reviveMode);
		ok(c, "Bits queue: " + rt.queue.size() + (rt.config.paidChaosMode ? " (chaos mode)" : " (every " + rt.config.paidSpacingSeconds + "s)")
			+ ", waiting channel-point effects: " + (s == null ? 0 : s.router.waitingCount()));
		if (s != null) {
			ok(c, "Live chat mobs: " + ChatMobs.countLive(s.server) + "/" + rt.config.maxLiveChatMobs + ", grace: " + s.rails.graceSecondsLeft() + "s");
			for (String w : s.router.describeWaiting()) ok(c, "  waiting: " + w);
		}
		return 1;
	}

	private static int effects(CommandContext<CommandSourceStack> c) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		List<String> on = EffectRegistry.enabled(rt.config);
		for (Effect e : EffectRegistry.all()) {
			String mark = on.contains(e.id()) ? "§a✔" : "§7✘";
			ok(c, mark + " §f" + e.id() + "§7 [" + e.baseTier().key() + "] " + e.description());
		}
		return on.size();
	}

	private static int test(CommandContext<CommandSourceStack> c, String args) {
		ChatLinkServer s = server(c);
		if (s == null) {
			c.getSource().sendFailure(Component.literal("ChatLink is not active in this world."));
			return 0;
		}
		String effect = c.getArgument("effect", String.class);
		ServerPlayer p = c.getSource().getPlayer();
		String viewer = p == null ? "Streamer" : p.getScoreboardName();
		Command cmd = TolerantParser.parse(effect + " viewer=" + viewer + " " + args);
		if (cmd == null) {
			c.getSource().sendFailure(Component.literal("Could not read: " + effect + " " + args));
			return 0;
		}
		Outcome o = s.router.test(cmd);
		if (o.ok()) ok(c, "Test " + effect + ": " + o.detail());
		else c.getSource().sendFailure(Component.literal("Test " + effect + " refused: " + o.reason()));
		return o.ok() ? 1 : 0;
	}

	private static int queue(CommandContext<CommandSourceStack> c) {
		List<EffectQueue.Entry> entries = ChatLinkRuntime.get().queue.snapshot();
		ok(c, entries.size() + " bits effects queued.");
		int i = 1;
		for (EffectQueue.Entry e : entries) {
			ok(c, "  " + i++ + ". " + e.effect + " from " + e.viewer + (e.heldReason == null || e.heldReason.isEmpty() ? "" : " §7(held: " + e.heldReason + ")"));
			if (i > 15) {
				ok(c, "  …");
				break;
			}
		}
		return entries.size();
	}

	private static int queueFire(CommandContext<CommandSourceStack> c) {
		ChatLinkServer s = server(c);
		if (s == null) return 0;
		int n = s.router.drainPaid(true);
		ok(c, n == 0 ? "Nothing could run right now (see /chatlink queue)." : "Fired " + n + " queued effect(s).");
		return n;
	}

	private static int queueClear(CommandContext<CommandSourceStack> c) {
		int n = ChatLinkRuntime.get().queue.clear();
		ok(c, "Discarded " + n + " queued effect(s).");
		return n;
	}

	private static int panic(CommandContext<CommandSourceStack> c, boolean pause) {
		ChatLinkRuntime.get().setPanic(pause, "streamer");
		ok(c, pause ? "Chat effects paused." : "Chat effects resumed.");
		return 1;
	}

	private static int revive(CommandContext<CommandSourceStack> c) {
		ChatLinkServer s = server(c);
		if (s == null) return 0;
		String why = s.revive.revive("streamer");
		if (why == null) ok(c, "Reviving.");
		else c.getSource().sendFailure(Component.literal("Cannot revive: " + why));
		return why == null ? 1 : 0;
	}

	private static int stats(CommandContext<CommandSourceStack> c) {
		ChatLinkServer s = server(c);
		ServerPlayer p = s == null ? null : s.player();
		if (p == null) return 0;
		Map<String, Object> m = s.currentStats(p);
		for (String k : List.of("deaths", "day", "days_since_death", "longest_streak", "best_streak_ever", "hostile_kills", "passive_kills",
			"bosses_killed", "closest_call", "last_adv", "adv_count", "dist_total_km", "diamonds_mined", "chat_effects", "top_troublemaker", "top_helper", "life_deaths", "life_runs")) {
			ok(c, k + " = " + m.get(k));
		}
		s.sendFull("command");
		return 1;
	}
}
