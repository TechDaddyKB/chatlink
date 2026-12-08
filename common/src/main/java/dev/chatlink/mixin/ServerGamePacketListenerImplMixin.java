package dev.chatlink.mixin;

import dev.chatlink.ChatLink;
import dev.chatlink.server.ChatLinkServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * After a hardcore respawn vanilla switches the player to spectator ("Spectate World"). In the
 * AUTO revive mode ChatLink skips only that switch, so the player respawns in survival.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
	// A plain @Redirect (not MixinExtras) so the same mixin works on Fabric, NeoForge and Forge.
	@Redirect(method = "handleClientCommand", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;isHardcore()Z"))
	private boolean chatlink$respawnInSurvival(MinecraftServer server) {
		if (!server.isHardcore()) return false;
		ChatLinkServer s = ChatLink.active(server);
		return s == null || !s.revive.skipSpectator();
	}
}
