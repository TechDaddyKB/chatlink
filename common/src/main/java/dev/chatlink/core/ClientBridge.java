package dev.chatlink.core;

/**
 * What the server-side logic needs from the game client: toasts, sounds, screen tricks and menu
 * state. In single-player the client installs a direct implementation. A dedicated-server build
 * (v2) would send these as packets instead; until a client is present, calls do nothing.
 */
public interface ClientBridge {
	ClientBridge NONE = new ClientBridge() {
	};

	/** Toast and sound for a chat effect. */
	default void announce(String title, String body, boolean harmful) {
	}

	/** Client-only trick ("invert_mouse", "spin", "hotbar_lock", "slow_mouse") for some seconds. */
	default boolean trick(String id, int seconds) {
		return false;
	}

	/** Whether single-player is paused (asked only on versions whose server cannot tell, before 1.20.3). */
	default boolean gamePaused() {
		return false;
	}

	/** Whether the player has a screen open (inventory, chest, pause menu). */
	default boolean inMenu() {
		return false;
	}

	/** Presses the death screen's respawn button for the player (a chat revive arrived while it is open). */
	default void respawn() {
	}

	/** Opens ChatLink's settings screen (from /chatlink config). */
	default boolean openSettings() {
		return false;
	}

	/** Milliseconds spent in menus since the last call. */
	default long takeMenuMillis() {
		return 0;
	}
}
