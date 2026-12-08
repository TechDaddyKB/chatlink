package dev.chatlink.server.effect;

/**
 * Result of running an effect. {@code detail} is the short text shown in game and sent to Cuebot
 * ("3× Zombie"); {@code timedSeconds} adds a countdown to the HUD.
 */
public record Outcome(boolean ok, String reason, String detail, int timedSeconds) {
	public static Outcome done(String detail) {
		return new Outcome(true, "", detail, 0);
	}

	public static Outcome timed(String detail, int seconds) {
		return new Outcome(true, "", detail, seconds);
	}

	public static Outcome fail(String reason) {
		return new Outcome(false, reason, "", 0);
	}
}
