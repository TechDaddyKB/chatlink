package dev.chatlink.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.server.effect.ChatMobs;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Panic pause (F8), clear chat mobs (F9) and revive (unbound by default). */
final class Keybinds {
	private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("chatlink", "main"));
	private static KeyMapping panic;
	private static KeyMapping clearMobs;
	private static KeyMapping revive;

	private Keybinds() {
	}

	static void register() {
		panic = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.chatlink.panic", InputConstants.Type.KEYBOARD, InputConstants.KEY_F8, CATEGORY));
		clearMobs = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.chatlink.clear_mobs", InputConstants.Type.KEYBOARD, InputConstants.KEY_F9, CATEGORY));
		revive = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.chatlink.revive", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
	}

	static void tick(Minecraft mc) {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		while (panic.consumeClick()) {
			boolean pause = !rt.panicPaused();
			rt.setPanic(pause, "streamer");
			say(mc, pause ? "§cChat effects paused§r (press again to resume)" : "§aChat effects resumed");
		}
		while (clearMobs.consumeClick()) {
			rt.onServer(s -> {
				int n = ChatMobs.clear(s.server);
				mc.execute(() -> say(mc, "Removed " + n + " chat mobs"));
			});
		}
		while (revive.consumeClick()) {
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
