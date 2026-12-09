package dev.chatlink.neoforge;

import dev.chatlink.ChatLink;
import dev.chatlink.client.ChatLinkClientCore;
import dev.chatlink.client.Keybinds;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** NeoForge client: starts the runtime, keys, status line and the settings button in the Mods list. */
//? if >=1.20.5 {
@net.neoforged.fml.common.Mod(value = ChatLink.MOD_ID, dist = net.neoforged.api.distmarker.Dist.CLIENT)
//?}
public final class ChatLinkNeoForgeClient {
	public ChatLinkNeoForgeClient(IEventBus modBus, ModContainer container) {
		ChatLinkClientCore.init(FMLPaths.CONFIGDIR.get(), container.getModInfo().getVersion().toString());
		//? if >=1.20.5 {
		container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class, (mod, parent) -> ChatLinkClientCore.configScreen(parent));
		//?} else {
		//: container.registerExtensionPoint(net.neoforged.neoforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
			//: () -> new net.neoforged.neoforge.client.ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> ChatLinkClientCore.configScreen(parent)));
		//?}
		modBus.addListener((RegisterKeyMappingsEvent e) -> {
			//? if >=1.21.9 {
			e.registerCategory(Keybinds.CATEGORY);
			//?}
			Keybinds.all().forEach(e::register);
		});
		//? if >=1.21.6 {
		modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
			e.registerAboveAll(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.neoforged.neoforge.client.gui.GuiLayer.class)));
		//?} elif >=1.20.5 {
		//: modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
			//: e.registerAboveAll(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.minecraft.client.gui.LayeredDraw.Layer.class)));
		//?} else {
		//: modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiOverlaysEvent e) ->
			//: e.registerAboveAll(dev.chatlink.compat.Mc.id(ChatLink.MOD_ID, "status"), ChatLinkClientCore.hudLayer(net.neoforged.neoforge.client.gui.overlay.IGuiOverlay.class)));
		//?}
		//? if >=1.20.5 {
		NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> ChatLinkClientCore.tick(Minecraft.getInstance()));
		//?} else {
		//: NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TickEvent.ClientTickEvent e) -> {
			//: if (e.phase == net.neoforged.neoforge.event.TickEvent.Phase.END) ChatLinkClientCore.tick(Minecraft.getInstance());
		//: });
		//?}
		NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent e) -> ChatLinkClientCore.stopping());
	}
}
