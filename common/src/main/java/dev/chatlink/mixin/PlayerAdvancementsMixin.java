package dev.chatlink.mixin;

import dev.chatlink.ChatLink;
import dev.chatlink.server.ChatLinkServer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabric has no "advancement earned" event; this hooks the moment its rewards are granted. */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
	@Shadow
	private ServerPlayer player;

	@Inject(method = "award", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V"))
	private void chatlink$onAward(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
		ChatLinkServer s = ChatLink.active(player.level().getServer());
		if (s != null) s.onAdvancement(player, holder);
	}
}
