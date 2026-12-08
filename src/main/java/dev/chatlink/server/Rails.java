package dev.chatlink.server;

import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.server.effect.ChatMobs;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectContext;
import dev.chatlink.server.effect.Tier;

/**
 * Safety rails for channel-point effects (bits effects skip them). Timers count server ticks, so
 * a paused game does not eat into a grace period.
 */
public final class Rails {
	private final ChatLinkServer s;
	private long graceUntil;
	private String graceWhy = "";
	private long lastHarmful = Long.MIN_VALUE / 2;

	Rails(ChatLinkServer s) {
		this.s = s;
	}

	public void grace(int seconds, String why) {
		if (seconds <= 0) return;
		long until = s.now() + seconds * 20L;
		if (until > graceUntil) {
			graceUntil = until;
			graceWhy = why;
		}
	}

	public void noteHarmful() {
		lastHarmful = s.now();
	}

	public int graceSecondsLeft() {
		return (int) Math.max(0, (graceUntil - s.now() + 19) / 20);
	}

	/** Reason the effect must wait, or null if the rails allow it now. */
	public String check(EffectContext ctx, Effect e, Tier tier) {
		ChatLinkConfig c = ctx.cfg;
		if (!c.railsEnabled) return null;
		if (tier.harmful() && s.now() < graceUntil) return "grace_" + graceWhy;
		if (tier.risky() && ctx.player.getHealth() < c.lowHealthThreshold) return "low_health";
		if (tier.risky() && !ctx.player.onGround() && ctx.player.fallDistance > 3) return "falling";
		if (tier.harmful() && s.now() < lastHarmful + c.harmfulGapSeconds * 20L) return "cooldown";
		if (e.category() == Effect.Category.MOB && ChatMobs.countLive(ctx.server) + Math.max(1, ctx.amount) > c.maxLiveChatMobs) return "mob_cap";
		return null;
	}
}
