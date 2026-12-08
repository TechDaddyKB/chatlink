package dev.chatlink.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.chatlink.ChatLink;
import dev.chatlink.server.ChatLinkServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * After a hardcore respawn vanilla switches the player to spectator ("Spectate World"). In the
 * AUTO revive mode ChatLink skips only that switch, so the player respawns in survival.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	@ModifyExpressionValue(method = "handleClientCommand", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;isHardcore()Z"))
	private boolean chatlink$respawnInSurvival(boolean hardcore) {
		if (!hardcore) return false;
		ChatLinkServer s = ChatLink.active(player.level().getServer());
		return s == null || !s.revive.skipSpectator();
	}
}
