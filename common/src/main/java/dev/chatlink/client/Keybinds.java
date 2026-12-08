package dev.chatlink.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.server.effect.ChatMobs;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Panic pause (F8), clear chat mobs (F9) and revive (unbound). Each loader registers these. */
public final class Keybinds {
	public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("chatlink", "main"));
	public static final KeyMapping PANIC = new KeyMapping("key.chatlink.panic", InputConstants.KEY_F8, CATEGORY);
	public static final KeyMapping CLEAR_MOBS = new KeyMapping("key.chatlink.clear_mobs", InputConstants.KEY_F9, CATEGORY);
	public static final KeyMapping REVIVE = new KeyMapping("key.chatlink.revive", InputConstants.UNKNOWN.getValue(), CATEGORY);

	private Keybinds() {
	}

	public static List<KeyMapping> all() {
		return List.of(PANIC, CLEAR_MOBS, REVIVE);
	}

	static void tick(Minecraft mc) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		while (PANIC.consumeClick()) {
			boolean pause = !rt.panicPaused();
			rt.setPanic(pause, "streamer");
			say(mc, pause ? "§cChat effects paused§r (press again to resume)" : "§aChat effects resumed");
		}
		while (CLEAR_MOBS.consumeClick()) {
			rt.onServer(s -> {
				int n = ChatMobs.clear(s.server);
				mc.execute(() -> say(mc, "Removed " + n + " chat mobs"));
			});
		}
		while (REVIVE.consumeClick()) {
			rt.onServer(s -> {
				String why = s.revive.revive("streamer");
				if (why != null) mc.execute(() -> say(mc, "Cannot revive: " + why));
			});
		}
	}

	private static void say(Minecraft mc, String text) {
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§6[ChatLink]§r " + text));
	}
}
