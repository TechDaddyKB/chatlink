package dev.chatlink.neoforge;

import dev.chatlink.ChatLink;
import dev.chatlink.client.ChatLinkClientCore;
import dev.chatlink.client.Keybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** NeoForge client: starts the runtime, keys, status line and the settings button in the Mods list. */
@Mod(value = ChatLink.MOD_ID, dist = Dist.CLIENT)
public final class ChatLinkNeoForgeClient {
	public ChatLinkNeoForgeClient(IEventBus modBus, ModContainer container) {
		ChatLinkClientCore.init(FMLPaths.CONFIGDIR.get(), container.getModInfo().getVersion().toString());
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> ChatLinkClientCore.configScreen(parent));
		modBus.addListener((RegisterKeyMappingsEvent e) -> {
			e.registerCategory(Keybinds.CATEGORY);
			Keybinds.all().forEach(e::register);
		});
		modBus.addListener((RegisterGuiLayersEvent e) ->
			e.registerAboveAll(Identifier.fromNamespaceAndPath(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(GuiLayer.class)));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ChatLinkClientCore.tick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent e) -> ChatLinkClientCore.stopping());
	}
}
