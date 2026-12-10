package dev.chatlink.server;

import dev.chatlink.compat.Mc;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.protocol.Msg;
import dev.chatlink.server.effect.ChatMobs;
import dev.chatlink.server.stats.GlobalProfile;
import dev.chatlink.server.stats.RunData;
import dev.chatlink.server.stats.StatTracker;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.storage.LevelResource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ChatLink for one open world (one integrated server). Tracks stats, sends them to Cuebot and
 * owns the command router, rails and revive logic. Every method runs on the server thread.
 */
public final class ChatLinkServer {
	public final MinecraftServer server;
	public final ChatLinkRuntime runtime;
	public final CommandRouter router;
	public final Rails rails;
	public final ReviveManager revive;

	private final RunData run;
	private final String runId;
	private long tick;
	private long nextBatchTick;
	private Map<String, Object> lastSent = new LinkedHashMap<>();
	private boolean wasOnFire;
	private boolean dirty;

	public ChatLinkServer(MinecraftServer server, ChatLinkRuntime runtime) {
		this.server = server;
		this.runtime = runtime;
		this.run = RunData.load(server.getWorldPath(LevelResource.ROOT).resolve("chatlink").resolve("run.json"));
		this.runId = run.runId;
		boolean counted = server.isHardcore() || runtime.config.countNonHardcoreWorlds;
		runtime.profile.run(runId, worldName(), server.isHardcore(), counted);
		run.save();
		this.rails = new Rails(this);
		this.revive = new ReviveManager(this);
		this.router = new CommandRouter(this);
	}

	// ---------------------------------------------------------------- accessors

	public ChatLinkConfig cfg() {
		return runtime.config;
	}

	public RunData run() {
		return run;
	}

	public long now() {
		return tick;
	}

	public String worldName() {
		return server.getWorldData().getLevelName();
	}

	/** The player whose stats are tracked: the single-player host. */
	public ServerPlayer player() {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		if (players.isEmpty()) return null;
		var host = server.getSingleplayerProfile();
		if (host != null) {
			//? if >=1.21.9 {
			for (ServerPlayer p : players) if (Objects.equals(p.getGameProfile().id(), host.id())) return p;
			//?} else {
			//: for (ServerPlayer p : players) if (Objects.equals(p.getGameProfile().getId(), host.getId())) return p;
			//?}
		}
		return players.get(0);
	}

	public boolean isTracked(Entity e) {
		return e instanceof ServerPlayer p && p == player();
	}

	public int deaths(ServerPlayer p) {
		return p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
	}

	public void send(Msg m) {
		runtime.send(m);
	}

	public void markDirty() {
		dirty = true;
	}

	/** One line in the player's chat, if enabled. */
	public void feedback(String text) {
		ServerPlayer p = player();
		if (p != null && cfg().feedbackChatLine) p.sendSystemMessage(Component.literal("§6[ChatLink]§r " + text));
	}

	// ---------------------------------------------------------------- lifecycle

	/** The link came up while this world is open. Before the player joins, onJoin sends everything. */
	public void onConnected() {
		if (player() == null) return;
		send(runtime.hello());
		runtime.sendCapabilities();
		sendFull("reconnect");
	}

	public void onJoin(ServerPlayer p) {
		if (!isTracked(p)) return;
		rails.grace(cfg().graceJoinSeconds, "join");
		send(runtime.hello());
		runtime.sendCapabilities();
		sendFull("join");
		if (run.awaitingRevive) send(Msg.of("event").put("event", "awaiting_revive").put("deaths", deaths(p)));
	}

	public void tick() {
		tick++;
		runtime.serverTick = tick;
		ServerPlayer p = player();
		revive.tick();
		router.tick(p);
		if (p != null && tick % 20 == 0) poll(p);
		if (p != null && tick >= nextBatchTick) {
			nextBatchTick = tick + cfg().statBatchSeconds * 20L;
			sendDelta(p);
		}
		if (dirty && tick % 200 == 0) save();
		List<ChatLinkRuntime.Timer> timers = runtime.timers;
		if (!timers.isEmpty() && timers.stream().anyMatch(t -> t.endTick() <= tick)) {
			runtime.timers = timers.stream().filter(t -> t.endTick() > tick).toList();
		}
	}

	public void save() {
		dirty = false;
		ServerPlayer p = player();
		if (p != null) {
			Map<String, Object> snap = StatTracker.snapshot(server, p, run, false);
			runtime.profile.update(runId, snap, ((Number) snap.get("longest_streak")).intValue());
		}
		run.save();
		runtime.profile.save();
	}

	public void close() {
		router.refuseAllWaiting("world_closed");
		save();
		send(Msg.of("event").put("event", "world_closed").put("world", worldName()));
	}

	// ---------------------------------------------------------------- stats out

	public Map<String, Object> currentStats(ServerPlayer p) {
		Map<String, Object> snap = StatTracker.snapshot(server, p, run, cfg().sendPosition);
		runtime.profile.update(runId, snap, ((Number) snap.get("longest_streak")).intValue());
		Map<String, Object> all = new LinkedHashMap<>(snap);
		all.putAll(runtime.profile.lifetime());
		all.put("paused", runtime.panicPaused());
		all.put("queue_len", runtime.queue.size());
		return all;
	}

	public void sendFull(String reason) {
		ServerPlayer p = player();
		if (p == null) return;
		Map<String, Object> all = currentStats(p);
		lastSent = all;
		nextBatchTick = tick + cfg().statBatchSeconds * 20L;
		send(Msg.of("stats").put("scope", "full").put("reason", reason).put("in_world", true).putAll(all));
	}

	private void sendDelta(ServerPlayer p) {
		Map<String, Object> all = currentStats(p);
		Map<String, Object> changed = new LinkedHashMap<>();
		for (Map.Entry<String, Object> e : all.entrySet()) {
			if (!Objects.equals(e.getValue(), lastSent.get(e.getKey()))) changed.put(e.getKey(), e.getValue());
		}
		lastSent = all;
		if (!changed.isEmpty()) send(Msg.of("stats").put("scope", "delta").putAll(changed));
	}

	/** Forces the next batch to go out on the next tick (after a death, revive...). */
	public void flushSoon() {
		nextBatchTick = tick + 1;
	}

	// ---------------------------------------------------------------- once a second

	private void poll(ServerPlayer p) {
		BlockPos pos = p.blockPosition();
		p.level().getBiome(pos).unwrapKey().ifPresent(k -> {
			if (run.biomes.add(k.identifier().toString())) dirty = true;
		});
		if (!p.isSpectator()) {
			run.dimSeconds.merge(p.level().dimension().identifier().getPath(), 1L, Long::sum);
			if (pos.getY() < run.deepestY) run.deepestY = pos.getY();
			if (pos.getY() > run.highestY) run.highestY = pos.getY();
		}
		boolean fire = p.isOnFire();
		if (fire && !wasOnFire) run.timesOnFire++;
		wasOnFire = fire;
		run.menuMillis += runtime.bridge().takeMenuMillis();
		dirty = true;

		long day = StatTracker.day(server);
		if (day != run.lastDaySeen) {
			boolean first = run.lastDaySeen < 0;
			run.lastDaySeen = day;
			long since = StatTracker.daysSinceDeath(run, day);
			if (!first) {
				send(Msg.of("event").put("event", "new_day").put("day", day).put("days_since_death", since)
					.put("longest_streak", Math.max(run.longestStreak, since)));
				flushSoon();
			}
			// A record beats every earlier streak: other worlds and earlier lives in this one.
			long best = Math.max(runtime.profile.bestStreakExcept(runId), run.longestStreak);
			boolean counted = server.isHardcore() || cfg().countNonHardcoreWorlds;
			if (counted && best > 0 && since > best && !run.recordAnnounced) {
				run.recordAnnounced = true;
				send(Msg.of("event").put("event", "record").put("days", since).put("previous_best", best));
			}
		}
	}

	// ---------------------------------------------------------------- game events (from ChatLink)

	public void onDamaged(LivingEntity entity, DamageSource source, float taken) {
		if (!isTracked(entity)) return;
		ServerPlayer p = (ServerPlayer) entity;
		Entity attacker = source.getEntity();
		Entity direct = source.getDirectEntity();
		if (ChatMobs.isChat(attacker) || ChatMobs.isChat(direct)) {
			run.chatDamage += taken;
			dirty = true;
		}
		if (!p.isAlive() || p.getHealth() <= 0) return;
		if (run.closestCallHp < 0 || p.getHealth() < run.closestCallHp) run.closestCallHp = p.getHealth();
		if (source.is(DamageTypes.FALL)) run.fallsSurvived++;
		if (source.is(DamageTypeTags.IS_EXPLOSION) && attacker instanceof Creeper) run.creeperBlastsSurvived++;
		dirty = true;
	}

	/** Called for every tracked-player death, including ones cancelled by revive-in-place. */
	public void onDeath(ServerPlayer p, DamageSource source, boolean inPlace) {
		long day = StatTracker.day(server);
		long since = StatTracker.daysSinceDeath(run, day);
		run.longestStreak = Math.max(run.longestStreak, since);
		run.lastDeathDay = day;
		run.recordAnnounced = false;
		Entity killer = source.getEntity();
		Entity direct = source.getDirectEntity();
		run.lastDeathCause = source.getLocalizedDeathMessage(p).getString();
		run.lastDeathKiller = killer == null ? "" : EntityType.getKey(killer.getType()).getPath();
		run.lastDeathX = p.getBlockX();
		run.lastDeathY = p.getBlockY();
		run.lastDeathZ = p.getBlockZ();
		run.lastDeathDim = p.level().dimension().identifier().getPath();
		boolean byChat = ChatMobs.isChat(killer) || ChatMobs.isChat(direct);
		String viewer = "";
		if (byChat) {
			run.chatDeaths++;
			Entity src = ChatMobs.isChat(killer) ? killer : direct;
			viewer = src.getCustomName() != null ? src.getCustomName().getString() : Objects.requireNonNullElse(ChatMobs.viewerOf(src), "");
		}
		if (inPlace) {
			// Vanilla never runs die(), so count the death the way it would have.
			p.awardStat(Stats.DEATHS);
			p.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_DEATH));
			p.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
			if (killer != null) p.awardStat(Stats.ENTITY_KILLED_BY.get(killer.getType()));
		}
		dirty = true;
		final String fViewer = viewer;
		final long fSince = since;
		// Sent on the next tick so the vanilla death counter has been updated.
		server.execute(() -> {
			ServerPlayer now = player();
			send(Msg.of("event").put("event", "death")
				.put("cause", run.lastDeathCause).put("killer", run.lastDeathKiller)
				.put("by_chat", byChat).put("viewer", fViewer)
				.put("x", run.lastDeathX).put("y", run.lastDeathY).put("z", run.lastDeathZ).put("dimension", run.lastDeathDim)
				.put("day", day).put("streak_lost", fSince).put("longest_streak", run.longestStreak)
				.put("deaths", now == null ? 0 : deaths(now))
				.put("hardcore", server.isHardcore()).put("revive_mode", cfg().reviveMode.name().toLowerCase(java.util.Locale.ROOT)));
			flushSoon();
			save();
		});
		revive.afterDeath(p, inPlace);
	}

	public void onKilledOther(Entity killer, LivingEntity killed) {
		if (!isTracked(killer)) return;
		String id = EntityType.getKey(killed.getType()).toString();
		if (Mc.tags(killed).contains(ChatMobs.TAG_MOB) && !Mc.hasOwner(killed)) {
			run.chatMobsKilled++;
			dirty = true;
		}
		if (StatTracker.BOSSES.contains(id)) {
			send(Msg.of("event").put("event", "boss_kill").put("boss", EntityType.getKey(killed.getType()).getPath())
				.put("name", killed.getType().getDescription().getString()).put("by_chat", ChatMobs.isChat(killed)));
			flushSoon();
		}
	}

	public void onAdvancement(ServerPlayer p, AdvancementHolder holder) {
		if (!isTracked(p)) return;
		var display = dev.chatlink.compat.Compat.advancementDisplay(holder);
		if (display.isEmpty()) return;
		run.lastAdv = dev.chatlink.compat.Compat.advancementTitle(display.get()).getString();
		dirty = true;
		send(Msg.of("event").put("event", "advancement").put("name", run.lastAdv)
			.put("id", dev.chatlink.compat.Compat.advancementId(holder)).put("kind", dev.chatlink.compat.Compat.advancementKind(display.get())));
		flushSoon();
	}

	public void onDimensionChange(ServerPlayer p) {
		if (isTracked(p)) rails.grace(cfg().graceDimensionSeconds, "dimension");
	}

	public void onWake(LivingEntity e) {
		if (isTracked(e)) rails.grace(cfg().graceSleepSeconds, "sleep");
	}
}
