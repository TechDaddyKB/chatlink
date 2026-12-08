package dev.chatlink.client;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.client.config.ConfigScreen;
import dev.chatlink.client.hud.StatusHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.nio.file.Path;

/**
 * The client half of ChatLink, called by each loader's client entrypoint: start the session
 * runtime, tick keys and tricks, draw the status line, open the settings screen.
 */
public final class ChatLinkClientCore {
	private static ClientBridgeImpl bridge;

	private ChatLinkClientCore() {
	}

	/** Once, when the client starts. {@code configDir} is the game's config folder. */
	public static void init(Path configDir, String modVersion) {
		ChatLinkRuntime rt = ChatLinkRuntime.start(configDir.resolve("chatlink"), modVersion);
		bridge = new ClientBridgeImpl();
		rt.setBridge(bridge);
	}

	/** End of every client tick. */
	public static void tick(Minecraft mc) {
		if (bridge == null) return;
		bridge.tick(mc);
		Keybinds.tick(mc);
	}

	/** The game is closing: give the player's own settings back and say goodbye. */
	public static void stopping() {
		if (bridge != null) bridge.endAll();
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		if (rt != null) {
			rt.profile.save();
			rt.transport.stop();
		}
	}

	public static void drawHud(GuiGraphicsExtractor g) {
		StatusHud.draw(g);
	}

	public static Screen configScreen(Screen parent) {
		return new ConfigScreen(parent);
	}
}
