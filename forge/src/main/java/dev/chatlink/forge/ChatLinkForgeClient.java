package dev.chatlink.forge;

import dev.chatlink.ChatLink;
import dev.chatlink.client.ChatLinkClientCore;
import dev.chatlink.client.Keybinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayer;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/** Forge client: starts the runtime, keys, status line and the settings button in the Mods list. */
final class ChatLinkForgeClient {
	private ChatLinkForgeClient() {
	}

	static void init(FMLJavaModLoadingContext context) {
		ChatLinkClientCore.init(FMLPaths.CONFIGDIR.get(), context.getContainer().getModInfo().getVersion().toString());
		context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
			() -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> ChatLinkClientCore.configScreen(parent)));
		RegisterKeyMappingsEvent.BUS.addListener(e -> {
			KeyMapping.Category.register(Keybinds.CATEGORY.id());
			Keybinds.all().forEach(e::register);
		});
		AddGuiOverlayLayersEvent.BUS.addListener(e ->
			e.getLayeredDraw().add(Identifier.fromNamespaceAndPath(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(ForgeLayer.class)));
		TickEvent.ClientTickEvent.Post.BUS.addListener(e -> ChatLinkClientCore.tick(Minecraft.getInstance()));
		GameShuttingDownEvent.BUS.addListener(e -> ChatLinkClientCore.stopping());
	}
}
