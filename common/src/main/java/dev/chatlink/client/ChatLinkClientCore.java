package dev.chatlink.client;

import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.client.config.ConfigScreen;
import dev.chatlink.client.hud.StatusHud;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
//: import net.minecraft.client.gui.GuiGraphics;
//?}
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
		openTestWorld(mc);
		bridge.tick(mc);
		Keybinds.tick(mc);
	}

	/**
	 * Tests only (-Dchatlink.test.openWorld=name): opens that world once the title screen is up.
	 * Forge opens a quick-play world before it starts its event bus, so the test harness uses
	 * this on Forge instead of --quickPlaySingleplayer.
	 */
	private static String testWorld = System.getProperty("chatlink.test.openWorld");

	private static void openTestWorld(Minecraft mc) {
		if (testWorld == null || !(ClientCompat.screen(mc) instanceof net.minecraft.client.gui.screens.TitleScreen title)) return;
		String world = testWorld;
		testWorld = null;
		//? if >=1.20.5 {
		mc.createWorldOpenFlows().openWorld(world, () -> ClientCompat.setScreen(mc, title));
		//?} elif >=1.20.3 {
		//: mc.createWorldOpenFlows().checkForBackupAndLoad(world, () -> ClientCompat.setScreen(mc, title));
		//?} else {
		//: mc.createWorldOpenFlows().loadLevel(title, world);
		//?}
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

	//? if >=26.1 {
	public static void drawHud(GuiGraphicsExtractor g) {
	//?} else {
	//: public static void drawHud(GuiGraphics g) {
	//?}
		StatusHud.draw(g);
	}

	/**
	 * The status line as an instance of a loader's HUD layer interface (Fabric's HudElement,
	 * NeoForge's GuiLayer, Forge's ForgeLayer). Their draw method takes (graphics, deltaTracker) up
	 * to 26.3 and (graphics) from 26.4, so the instance is a small proxy that accepts either.
	 */
	@SuppressWarnings("unchecked")
	public static <T> T hudLayer(Class<T> layerInterface) {
		return (T) java.lang.reflect.Proxy.newProxyInstance(layerInterface.getClassLoader(), new Class<?>[]{layerInterface}, (proxy, method, args) -> {
			if (method.getDeclaringClass() == Object.class) {
				return switch (method.getName()) {
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == args[0];
					default -> "ChatLink status line";
				};
			}
			if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
			// The graphics argument is first, except for NeoForge's IGuiOverlay before 1.20.5 (gui first).
			if (args != null) for (Object arg : args) {
				//? if >=26.1 {
				if (arg instanceof GuiGraphicsExtractor g) {
				//?} else {
				//: if (arg instanceof GuiGraphics g) {
				//?}
					drawHud(g);
					break;
				}
			}
			return null;
		});
	}

	public static Screen configScreen(Screen parent) {
		return new ConfigScreen(parent);
	}
}
