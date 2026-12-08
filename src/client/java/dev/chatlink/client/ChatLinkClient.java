package dev.chatlink.client;

import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.client.hud.StatusHud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

/** Starts the session runtime (connection to Cuebot), HUD, keys and the client side of effects. */
public final class ChatLinkClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		String version = FabricLoader.getInstance().getModContainer(ChatLink.MOD_ID)
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
		ChatLinkRuntime rt = ChatLinkRuntime.start(FabricLoader.getInstance().getConfigDir().resolve("chatlink"), version);
		ClientBridgeImpl bridge = new ClientBridgeImpl();
		rt.setBridge(bridge);
		Keybinds.register();
		StatusHud.register();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			bridge.tick(mc);
			Keybinds.tick(mc);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			bridge.endAll();
			rt.profile.save();
			rt.transport.stop();
		});
	}
}
