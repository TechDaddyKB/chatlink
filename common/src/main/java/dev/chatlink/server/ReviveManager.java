package dev.chatlink.server;

import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.protocol.Msg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.Locale;

/**
 * Hardcore deaths. Vanilla turns a dead hardcore player into a spectator when they click
 * "Spectate World". Depending on the setting ChatLink instead:
 * AUTO     - lets them respawn normally (see ServerGamePacketListenerImplMixin);
 * CHAT     - keeps them spectating until chat (or the streamer) pays for a revive;
 * IN_PLACE - cancels the death and stands them back up where they fell.
 */
public final class ReviveManager {
	private final ChatLinkServer s;
	/** A revive arrived while the player was still on the death screen. */
	private boolean pendingRevive;
	private String pendingBy = "";
	private long invulnerableUntil;
	private boolean reviveNextTick;
	/** AUTO revive: make sure the respawned player is in survival on the next tick. */
	private boolean survivalNextTick;

	ReviveManager(ChatLinkServer s) {
		this.s = s;
	}

	private ChatLinkConfig cfg() {
		return s.cfg();
	}

	/** Every server tick. */
	public void tick() {
		if (survivalNextTick) {
			// The respawn mixin normally prevents hardcore's spectator switch; where mixins are not
			// used (Forge before 1.20.6) the switch happens and is undone here.
			survivalNextTick = false;
			ServerPlayer p = s.player();
			if (p != null && p.isSpectator()) p.setGameMode(GameType.SURVIVAL);
		}
		if (!reviveNextTick) return;
		reviveNextTick = false;
		ServerPlayer p = s.player();
		if (p != null && !p.isDeadOrDying()) doRevive(p, pendingBy);
	}

	public boolean invulnerable() {
		return s.now() < invulnerableUntil;
	}

	/** Asked by the respawn mixin: should the hardcore spectator switch be skipped? */
	public boolean skipSpectator() {
		return s.server.isHardcore() && cfg().reviveMode == ChatLinkConfig.ReviveMode.AUTO;
	}

	/** True if the death should be cancelled (IN_PLACE). Totems still work: we step aside for them. */
	public boolean cancelDeath(ServerPlayer p) {
		if (!s.server.isHardcore() || cfg().reviveMode != ChatLinkConfig.ReviveMode.IN_PLACE) return false;
		return !(p.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND).is(Items.TOTEM_OF_UNDYING)
			|| p.getInventory().getItem(Inventory.SLOT_OFFHAND).is(Items.TOTEM_OF_UNDYING));
	}

	/** After a death was recorded. */
	public void afterDeath(ServerPlayer p, boolean inPlace) {
		if (!s.server.isHardcore()) return;
		if (inPlace) {
			standUp(p);
			finishRevive(p, "in_place", "auto");
			return;
		}
		if (cfg().reviveMode == ChatLinkConfig.ReviveMode.CHAT) {
			s.run().awaitingRevive = true;
			s.send(Msg.of("event").put("event", "awaiting_revive").put("deaths", s.deaths(p)));
			s.feedback("§cYou died. Waiting for chat to revive you…");
		}
	}

	/** Fabric AFTER_RESPAWN for a death (not an End exit). */
	public void afterRespawn(ServerPlayer p) {
		if (!s.server.isHardcore()) {
			// Regular survival: vanilla respawn, but still keep chat off you for a moment.
			s.rails.grace(cfg().graceReviveSeconds, "respawn");
			return;
		}
		switch (cfg().reviveMode) {
			case AUTO -> {
				survivalNextTick = true;
				finishRevive(p, "auto", "auto");
			}
			case CHAT -> {
				if (pendingRevive) {
					// Vanilla switches to spectator right after this event; revive on the next tick.
					pendingRevive = false;
					reviveNextTick = true;
					s.run().awaitingRevive = true;
				} else {
					s.run().awaitingRevive = true;
				}
			}
			default -> {
			}
		}
	}

	/** A revive request from Cuebot, the keybind or /chatlink revive. Returns a refusal reason or null. */
	public String revive(String by) {
		if (!s.run().awaitingRevive) return "not_awaiting_revive";
		ServerPlayer p = s.player();
		if (p == null) return "no_player";
		if (p.isDeadOrDying() || p.isRemoved()) {
			// Still on the death screen: respawn for them; afterRespawn finishes the revive.
			pendingRevive = true;
			pendingBy = by;
			s.runtime.bridge().respawn();
			return null;
		}
		doRevive(p, by);
		return null;
	}

	private void doRevive(ServerPlayer p, String by) {
		ServerPlayer target = dev.chatlink.compat.Mc.toRespawnPoint(p);
		target.setGameMode(GameType.SURVIVAL);
		target.setHealth(Math.max(1, Math.min(target.getMaxHealth(), cfg().reviveHealth)));
		finishRevive(target, "chat", by);
	}

	private void standUp(ServerPlayer p) {
		p.setHealth(Math.max(1, Math.min(p.getMaxHealth(), cfg().reviveHealth)));
		p.setRemainingFireTicks(0);
		p.resetFallDistance();
		p.setDeltaMovement(0, 0, 0);
		if (p.getY() < p.level().getMinY() + 1) {
			dev.chatlink.compat.Mc.toRespawnPoint(p);
		}
		invulnerableUntil = s.now() + cfg().reviveInvulnerableSeconds * 20L;
	}

	private void finishRevive(ServerPlayer p, String mode, String by) {
		s.run().awaitingRevive = false;
		s.run().revives++;
		s.rails.grace(cfg().graceReviveSeconds, "revive");
		if (!"in_place".equals(mode)) invulnerableUntil = s.now() + cfg().reviveInvulnerableSeconds * 20L;
		s.send(Msg.of("event").put("event", "revive").put("mode", mode).put("by", by).put("revives", s.run().revives).put("deaths", s.deaths(p)));
		s.feedback("§aRevived" + ("auto".equals(by) ? "" : " by " + by) + "! (" + mode.replace('_', ' ').toLowerCase(Locale.ROOT) + ")");
		s.markDirty();
	}
}
