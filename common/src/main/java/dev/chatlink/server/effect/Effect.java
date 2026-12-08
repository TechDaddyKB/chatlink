package dev.chatlink.server.effect;

import java.util.function.Function;

/**
 * One thing chat can do.
 *
 * @param prepare  checks the command's arguments and resolves them into the context; returns a
 *                 refusal reason or null when the effect can run
 * @param tier     danger tier for this particular command (may depend on arguments)
 * @param mobTiers true when the mob tier switches gate it instead of the danger tier switches
 */
public record Effect(String id, Category category, Tier baseTier, String description, boolean mobTiers,
                     Function<EffectContext, String> prepare, Function<EffectContext, Tier> tier,
                     Function<EffectContext, Outcome> run) {
	public enum Category { GIFT, MOB, INVENTORY, CHAOS }
}
