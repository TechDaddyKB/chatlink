package dev.chatlink.server.effect;

import dev.chatlink.core.ChatLinkConfig;
import net.minecraft.ChatFormatting;

/** How much an effect can hurt the run. Each tier has an on/off switch in the settings. */
public enum Tier {
	HELPFUL(ChatFormatting.GREEN),
	HARMLESS(ChatFormatting.YELLOW),
	ANNOYING(ChatFormatting.GOLD),
	DANGEROUS(ChatFormatting.RED),
	LETHAL(ChatFormatting.DARK_RED);

	public final ChatFormatting color;

	Tier(ChatFormatting color) {
		this.color = color;
	}

	public boolean allowed(ChatLinkConfig c) {
		return switch (this) {
			case HELPFUL -> c.allowHelpful;
			case HARMLESS -> c.allowHarmless;
			case ANNOYING -> c.allowAnnoying;
			case DANGEROUS -> c.allowDangerous;
			case LETHAL -> c.allowLethal;
		};
	}

	/** Counts toward "troublemaker" and the minimum gap between harmful effects. */
	public boolean harmful() {
		return ordinal() >= ANNOYING.ordinal();
	}

	/** Held by the low-health guard. */
	public boolean risky() {
		return ordinal() >= DANGEROUS.ordinal();
	}

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
