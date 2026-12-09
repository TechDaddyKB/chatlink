package dev.chatlink.server;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.EffectQueue;
import dev.chatlink.core.protocol.Command;
import dev.chatlink.core.protocol.Msg;
import dev.chatlink.core.protocol.TolerantParser;
import dev.chatlink.server.effect.ChatMobs;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectContext;
import dev.chatlink.server.effect.EffectRegistry;
import dev.chatlink.server.effect.Outcome;
import dev.chatlink.server.effect.Tier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns Cuebot commands into effects and answers every one of them.
 * <ul>
 *   <li>Channel points (refundable): run now if allowed; if only waiting on something that will
 *       pass (pause, grace, low health...) wait up to N seconds, then answer {@code refused} so
 *       Cuebot can refund.</li>
 *   <li>Bits (not refundable): saved to the queue and run one at a time with a gap (or all at once
 *       in chaos mode). They skip the safety rails but respect the on/off switches.</li>
 * </ul>
 */
public final class CommandRouter {
	/**
	 * Refusal reasons that mean "a switch is off": queued bits effects wait for the switch instead.
	 * A mob, item or potion that is not on the lists is refused instead (a typo would wait forever).
	 */
	private static final Set<String> SWITCH_REASONS = Set.of("disabled", "tier_disabled");
	private static final Pattern REDEMPTION = Pattern.compile("redemptionId\"?\\s*[:=]\\s*\"?([A-Za-z0-9_-]+)");
	private static final Pattern REWARD = Pattern.compile("rewardId\"?\\s*[:=]\\s*\"?([A-Za-z0-9_-]+)");

	private record Waiting(Command cmd, long deadline, String[] lastReason) {
	}

	private final ChatLinkServer s;
	private final List<Waiting> waiting = new ArrayList<>();
	private long nextPaidTick;

	CommandRouter(ChatLinkServer s) {
		this.s = s;
	}

	private ChatLinkConfig cfg() {
		return s.cfg();
	}

	private ChatLinkRuntime rt() {
		return s.runtime;
	}

	// ---------------------------------------------------------------- inbound

	public void handle(String raw) {
		Command cmd = TolerantParser.parse(raw);
		if (cmd == null) {
			boolean tooLong = raw.length() > TolerantParser.MAX_LENGTH;
			String start = tooLong ? raw.substring(0, 4096) : raw; // look for the refund ids near the start only
			Matcher r = REDEMPTION.matcher(start);
			Matcher w = REWARD.matcher(start);
			String redemption = r.find() ? r.group(1) : "";
			ChatLink.LOG.warn("ChatLink: could not read command from Cuebot: {}", raw.length() > 200 ? raw.substring(0, 200) + "…" : raw);
			// A redemption id means channel points: say so, so the bot refunds it.
			s.send(Msg.of("result").put("status", "refused").put("reason", tooLong ? "too_long" : "parse").put("refundable", !redemption.isEmpty())
				.put("redemptionId", redemption).put("rewardId", w.find() ? w.group(1) : "")
				.put("raw", raw.length() > 200 ? raw.substring(0, 200) : raw));
			return;
		}
		switch (cmd.cmd()) {
			case "ping" -> s.send(Msg.of("pong").put("reqId", cmd.reqId()).put("in_world", true));
			case "hello" -> s.send(rt().hello());
			case "capabilities" -> rt().sendCapabilities();
			case "get_all", "stats" -> s.sendFull("request");
			case "get" -> sendStat(cmd);
			case "pause" -> rt().setPanic(true, cmd.viewer());
			case "resume" -> rt().setPanic(false, cmd.viewer());
			case "clear_mobs" -> {
				int n = ChatMobs.clear(s.server);
				reply(cmd, "done", "", "removed " + n + " chat mobs", null);
			}
			case "revive" -> {
				String why = s.revive.revive(cmd.viewer());
				reply(cmd, why == null ? "done" : "refused", why == null ? "" : why, why == null ? "revive" : "", null);
			}
			default -> effect(cmd);
		}
	}

	private void sendStat(Command cmd) {
		ServerPlayer p = s.player();
		String key = cmd.get("key", cmd.get("stat", ""));
		Object v = null;
		if (p != null) v = s.currentStats(p).get(key);
		else v = rt().profile.lifetime().get(key);
		s.send(Msg.of("stat").put("key", key).put("value", v == null ? "" : v).put("found", v != null)
			.put("reqId", cmd.reqId()).put("viewer", cmd.viewer()).put("in_world", true));
	}

	private void effect(Command cmd) {
		Effect e = EffectRegistry.get(cmd.cmd());
		if (e == null) {
			reply(cmd, "refused", "unknown_effect", "", null);
			return;
		}
		if (!cmd.refundable()) {
			rt().queue.add(cmd.raw(), e.id(), cmd.viewer());
			reply(cmd, "queued", "", "", null);
			return;
		}
		if (!cfg().isEffectEnabled(e.id())) {
			reply(cmd, "refused", "disabled", "", null);
			return;
		}
		if (rt().panicPaused()) {
			reply(cmd, "refused", "paused", "", null);
			return;
		}
		String[] reason = new String[1];
		if (tryRefundable(cmd, e, reason)) return;
		if (reason[0] != null && reason[0].startsWith("!")) { // permanent refusal
			reply(cmd, "refused", reason[0].substring(1), "", null);
			return;
		}
		waiting.add(new Waiting(cmd, System.currentTimeMillis() + cfg().refundWaitSeconds * 1000L, reason));
		reply(cmd, "accepted", reason[0], "waiting", null);
		rt().waitingCount = waiting.size();
	}

	/**
	 * Runs a refundable command if everything allows it. Returns true if it was answered (done or
	 * refused). Otherwise {@code reason[0]} holds why it must wait, or "!reason" for a refusal
	 * that waiting will not fix.
	 */
	private boolean tryRefundable(Command cmd, Effect e, String[] reason) {
		String nr = notReady();
		if (nr != null) {
			reason[0] = nr;
			return false;
		}
		ServerPlayer p = s.player();
		EffectContext ctx = new EffectContext(s.server, p, cmd, cfg(), s.run(), rt().bridge());
		String prep = safePrepare(e, ctx);
		if (prep != null) {
			reason[0] = "!" + prep;
			return false;
		}
		Tier tier = e.tier().apply(ctx);
		if (!e.mobTiers() && !tier.allowed(cfg())) {
			reason[0] = "!tier_disabled";
			return false;
		}
		String rail = s.rails.check(ctx, e, tier);
		if (rail != null) {
			reason[0] = rail;
			return false;
		}
		run(ctx, e, tier, false);
		return true;
	}

	// ---------------------------------------------------------------- every tick

	public void tick(ServerPlayer p) {
		if (!waiting.isEmpty()) {
			long now = System.currentTimeMillis();
			Iterator<Waiting> it = waiting.iterator();
			while (it.hasNext()) {
				Waiting w = it.next();
				Effect e = EffectRegistry.get(w.cmd.cmd());
				if (e == null || rt().panicPaused() || !cfg().isEffectEnabled(e.id())) {
					it.remove();
					reply(w.cmd, "refused", e == null ? "unknown_effect" : rt().panicPaused() ? "paused" : "disabled", "", null);
					continue;
				}
				String[] reason = new String[1];
				if (tryRefundable(w.cmd, e, reason)) {
					it.remove();
				} else if (reason[0] != null && reason[0].startsWith("!")) {
					it.remove();
					reply(w.cmd, "refused", reason[0].substring(1), "", null);
				} else if (now >= w.deadline) {
					it.remove();
					reply(w.cmd, "refused", "timeout_" + reason[0], "", null);
				} else {
					w.lastReason[0] = reason[0];
				}
			}
			rt().waitingCount = waiting.size();
		}
		drainPaid(false);
	}

	/** While the game is paused no ticks run; this still refuses expired channel-point effects. */
	public void expireWaiting() {
		long now = System.currentTimeMillis();
		Iterator<Waiting> it = waiting.iterator();
		while (it.hasNext()) {
			Waiting w = it.next();
			if (now >= w.deadline) {
				it.remove();
				reply(w.cmd, "refused", "timeout_game_paused", "", null);
			}
		}
		rt().waitingCount = waiting.size();
	}

	/**
	 * Runs queued bits effects. {@code force} (from /chatlink queue fire) ignores the spacing.
	 * Returns how many ran.
	 */
	public int drainPaid(boolean force) {
		EffectQueue q = rt().queue;
		if (q.size() == 0) return 0;
		String nr = rt().panicPaused() ? "paused" : notReady();
		List<EffectQueue.Entry> entries = q.snapshot();
		if (nr != null) {
			entries.forEach(en -> en.heldReason = nr);
			return 0;
		}
		if (!force && !cfg().paidChaosMode && s.now() < nextPaidTick) return 0;
		int ran = 0;
		for (EffectQueue.Entry en : entries) {
			Command cmd = TolerantParser.parse(en.raw);
			Effect e = cmd == null ? null : EffectRegistry.get(cmd.cmd());
			if (e == null) {
				q.remove(en);
				if (cmd != null) reply(cmd, "refused", "unknown_effect", "", null);
				continue;
			}
			if (!cfg().isEffectEnabled(e.id())) {
				en.heldReason = "disabled";
				continue;
			}
			EffectContext ctx = new EffectContext(s.server, s.player(), cmd, cfg(), s.run(), rt().bridge());
			String prep = safePrepare(e, ctx);
			if (prep != null && SWITCH_REASONS.contains(prep)) {
				en.heldReason = prep;
				continue;
			}
			Tier tier = prep == null ? e.tier().apply(ctx) : e.baseTier();
			if (prep == null && !e.mobTiers() && !tier.allowed(cfg())) {
				en.heldReason = "tier_disabled";
				continue;
			}
			q.remove(en);
			if (prep != null) {
				reply(cmd, "refused", prep, "", null);
			} else {
				run(ctx, e, tier, true);
			}
			ran++;
			if (!cfg().paidChaosMode) {
				nextPaidTick = s.now() + Math.max(0, cfg().paidSpacingSeconds) * 20L;
				if (!force) break; // /chatlink queue fire runs everything that can run
			}
		}
		return ran;
	}

	// ---------------------------------------------------------------- running

	/** Runs a command right away for /chatlink test: no rails, no switches, no queue. */
	public Outcome test(Command cmd) {
		Effect e = EffectRegistry.get(cmd.cmd());
		if (e == null) return Outcome.fail("unknown_effect");
		ServerPlayer p = s.player();
		if (p == null) return Outcome.fail("no_player");
		EffectContext ctx = new EffectContext(s.server, p, cmd, cfg(), s.run(), rt().bridge());
		String prep = safePrepare(e, ctx);
		if (prep != null) return Outcome.fail(prep);
		return run(ctx, e, e.tier().apply(ctx), false);
	}

	private Outcome run(EffectContext ctx, Effect e, Tier tier, boolean paid) {
		Outcome o;
		try {
			o = e.run().apply(ctx);
		} catch (Exception ex) {
			ChatLink.LOG.error("ChatLink: effect {} failed", e.id(), ex);
			o = Outcome.fail("error");
		}
		if (!o.ok()) {
			reply(ctx.cmd, "refused", o.reason(), "", tier);
			return o;
		}
		var run = s.run();
		run.chatEffects++;
		if (tier.harmful()) {
			run.chatHarmful++;
			run.troublemakers.merge(ctx.viewer, 1, Integer::sum);
			s.rails.noteHarmful();
		} else {
			run.chatHelpful++;
			run.helpers.merge(ctx.viewer, 1, Integer::sum);
		}
		s.markDirty();
		if (o.timedSeconds() > 0) {
			List<ChatLinkRuntime.Timer> t = new ArrayList<>(rt().timers);
			t.add(new ChatLinkRuntime.Timer(ctx.viewer + ": " + e.id().replace('_', ' '), s.now() + o.timedSeconds() * 20L));
			rt().timers = List.copyOf(t);
		}
		announce(ctx, tier, o.detail(), paid);
		reply(ctx.cmd, "done", "", o.detail(), tier);
		return o;
	}

	private void announce(EffectContext ctx, Tier tier, String detail, boolean paid) {
		if (cfg().feedbackChatLine) {
			MutableComponent line = Component.literal("[Chat] ").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE)
				.append(Component.literal(ctx.viewer).withStyle(net.minecraft.ChatFormatting.AQUA))
				.append(Component.literal(" " + detail).withStyle(tier.color));
			if (paid) line.append(Component.literal(" (bits)").withStyle(net.minecraft.ChatFormatting.GRAY));
			ctx.player.sendSystemMessage(line);
		}
		rt().bridge().announce(ctx.viewer, detail, tier.harmful());
	}

	private static String safePrepare(Effect e, EffectContext ctx) {
		try {
			return e.prepare().apply(ctx);
		} catch (Exception ex) {
			ChatLink.LOG.error("ChatLink: preparing {} failed", e.id(), ex);
			return "error";
		}
	}

	/** Why effects cannot run right now, or null. */
	private String notReady() {
		ServerPlayer p = s.player();
		if (p == null) return "no_player";
		if (dev.chatlink.compat.Mc.isPaused(s.server)) return "game_paused";
		if (p.isDeadOrDying() || p.isRemoved() || s.run().awaitingRevive || p.isSpectator()) return "player_dead";
		if (cfg().waitWhileInMenus && rt().bridge().inMenu()) return "in_menu";
		return null;
	}

	private void reply(Command cmd, String status, String reason, String detail, Tier tier) {
		Msg m = Msg.of("result")
			.put("status", status)
			.put("effect", cmd.cmd())
			.put("viewer", cmd.viewer())
			.put("refundable", cmd.refundable())
			.put("rewardId", cmd.rewardId())
			.put("redemptionId", cmd.redemptionId())
			.put("reqId", cmd.reqId())
			.put("reason", reason == null ? "" : reason)
			.put("detail", detail == null ? "" : detail)
			.put("tier", tier == null ? "" : tier.key())
			.put("queue_len", rt().queue.size());
		s.send(m);
	}

	/** The world is closing: refuse every waiting channel-point effect so the bot refunds it. */
	public void refuseAllWaiting(String reason) {
		for (Waiting w : waiting) reply(w.cmd, "refused", reason, "", null);
		waiting.clear();
		rt().waitingCount = 0;
	}

	public int waitingCount() {
		return waiting.size();
	}

	/** For /chatlink: the waiting channel-point effects, oldest first. */
	public List<String> describeWaiting() {
		List<String> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (Waiting w : waiting) {
			out.add(w.cmd.cmd() + " from " + w.cmd.viewer() + " (" + w.lastReason[0] + ", " + Math.max(0, (w.deadline - now) / 1000) + "s left)");
		}
		return out;
	}
}
