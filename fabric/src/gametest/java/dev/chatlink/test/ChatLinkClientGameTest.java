package dev.chatlink.test;

import com.google.gson.JsonObject;
import dev.chatlink.ChatLink;
import dev.chatlink.ChatLinkRuntime;
import dev.chatlink.core.ChatLinkConfig;
import dev.chatlink.core.protocol.TolerantParser;
import dev.chatlink.server.ChatLinkServer;
import dev.chatlink.server.effect.ChatMobs;
import dev.chatlink.server.effect.Effect;
import dev.chatlink.server.effect.EffectRegistry;
import dev.chatlink.server.effect.Outcome;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static dev.chatlink.test.MockCuebot.is;

/**
 * End to end: real client, real hardcore world, ChatLink talking to an in-process mock Cuebot.
 * Run with ./gradlew runClientGameTest (xvfb-run keeps the window off screen).
 */
@SuppressWarnings("UnstableApiUsage")
public class ChatLinkClientGameTest implements FabricClientGameTest {
	private ClientGameTestContext ctx;
	private MockCuebot mock;
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		this.ctx = context;
		// A busy test machine can take focus away; the pause menu would then hold effects back.
		context.runOnClient(mc -> mc.options.pauseOnLostFocus = false);
		if (Boolean.getBoolean("chatlink.liveCuebot")) {
			runLive();
			return;
		}
		if (Boolean.getBoolean("chatlink.makeWorld")) {
			// tools/smoke-test.sh: a plain survival world for other loaders to quick-play into.
			try (TestSingleplayerContext sp = ctx.worldBuilder()
				.adjustSettings(s -> s.setName("chatlink-smoke")).create()) {
				waitForChunks(sp);
				note("WORLD chatlink-smoke saved");
			}
			return;
		}
		try (MockCuebot m = new MockCuebot()) {
			this.mock = m;
			run();
		} catch (Exception e) {
			throw new AssertionError(e);
		} finally {
			notes.forEach(n -> System.out.println("[ChatLinkTest] " + n));
		}
	}

	private void run() throws Exception {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		ChatLinkConfig c = rt.config;
		c.serverUrl = mock.url();
		c.reconnectSeconds = 5;
		c.graceJoinSeconds = 2;
		c.harmfulGapSeconds = 0;
		c.paidSpacingSeconds = 1;
		c.refundWaitSeconds = 8;
		c.statBatchSeconds = 1;
		c.reviveMode = ChatLinkConfig.ReviveMode.CHAT;
		c.mobBossEnabled = false;
		c.allowLethal = true;
		c.waitWhileInMenus = false;
		rt.configChanged();

		// 1. Connects from the title screen: hello + capabilities + lifetime stats.
		int m0 = 0;
		await(m0, is("hello", "in_world", "false"), 600, "hello on title screen");
		await(m0, is("capabilities"), 200, "capabilities");
		await(m0, is("stats", "in_world", "false"), 200, "lifetime stats on title screen");
		note("PASS connect from title screen");

		// 2. Opening a hardcore world sends the full snapshot.
		int m1 = mock.mark();
		try (TestSingleplayerContext sp = ctx.worldBuilder()
			.adjustSettings(s -> {
				s.setGameMode(WorldCreationUiState.SelectedGameMode.HARDCORE);
				s.setName("ChatLink Test");
			}).create()) {
			waitForChunks(sp);
			JsonObject full = await(m1, is("stats", "scope", "full", "in_world", "true"), 600, "full stats on join");
			for (String k : List.of("deaths", "days_since_death", "longest_streak", "hostile_kills", "passive_kills", "best_streak_ever", "life_deaths", "adv_count", "last_adv", "chat_effects")) {
				check(full.has(k), "full snapshot has " + k);
			}
			check(full.get("hardcore").getAsBoolean(), "world is hardcore");
			for (String k : List.of("kills_zombie", "kills_creeper", "kills_ender_dragon", "kills_villager", "kills_iron_golem", "kills_cow")) {
				check(full.has(k) && full.get(k).getAsInt() == 0, "full snapshot has " + k + " = 0");
			}
			for (String k : List.of("kills_player", "kills_armor_stand", "kills_item", "kills_oak_boat")) check(!full.has(k), "no " + k);
			long killKeys = full.keySet().stream().filter(k -> k.startsWith("kills_")).count();
			note("PASS per-mob kill keys on join: " + killKeys + " mobs, all 0");
			ctx.waitTicks(40);
			long joins = mock.since(m1).stream().filter(is("stats", "scope", "full", "in_world", "true")).count();
			long hellos = mock.since(m1).stream().filter(is("hello", "in_world", "true")).count();
			check(joins == 1 && hellos == 1, "one hello and one full snapshot on join (got " + hellos + " / " + joins + ")");
			note("PASS full snapshot on join (" + full.size() + " keys), sent once");
			ctx.takeScreenshot("chatlink-joined");

			// 3. Channel-point heal runs at once.
			int m = mock.mark();
			mock.send("{\"cmd\":\"heal\",\"viewer\":\"tester\",\"rewardId\":\"rw\",\"redemptionId\":\"r1\"}");
			await(m, is("result", "redemptionId", "r1", "status", "done"), 200, "heal done");
			note("PASS heal (refundable) done");

			// 4. Harmful effects wait out the join grace, then run.
			ctx.waitTicks(60);
			m = mock.mark();
			mock.send("{\"cmd\":\"spawn\",\"tier\":\"low\",\"count\":2,\"viewer\":\"mobber\",\"redemptionId\":\"r2\"}");
			await(m, is("result", "redemptionId", "r2", "status", "done"), 400, "spawn low done");
			int chatMobs = sp.getServer().computeOnServer(ChatMobs::countLive);
			check(chatMobs == 2, "2 chat mobs alive (got " + chatMobs + ")");
			note("PASS spawn tier=low count=2");

			// 4b. A chat mob the player tames is theirs: not counted, not removed by clear_mobs.
			m = mock.mark();
			mock.send("{\"cmd\":\"spawn_passive\",\"mob\":\"llama\",\"count\":2,\"viewer\":\"farmer\",\"redemptionId\":\"r2b\"}");
			await(m, is("result", "redemptionId", "r2b", "status", "done"), 400, "spawn_passive llama done");
			java.util.UUID tamedId = sp.getServer().computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (net.minecraft.world.entity.Entity e : p.level().getAllEntities()) {
					if (e instanceof net.minecraft.world.entity.animal.equine.Llama l && ChatMobs.isChat(l)) {
						l.tameWithName(p);
						return l.getUUID();
					}
				}
				return null;
			});
			check(tamedId != null, "found a chat llama to tame");
			chatMobs = sp.getServer().computeOnServer(ChatMobs::countLive);
			check(chatMobs == 3, "tamed llama no longer counted: 3 chat mobs (got " + chatMobs + ")");
			m = mock.mark();
			mock.send("{\"cmd\":\"clear_mobs\",\"viewer\":\"mod\"}");
			await(m, is("result", "effect", "clear_mobs", "status", "done"), 200, "clear_mobs done");
			boolean tamedAlive = sp.getServer().computeOnServer(s -> {
				net.minecraft.world.entity.Entity e = s.getPlayerList().getPlayers().getFirst().level().getEntity(tamedId);
				return e != null && e.isAlive();
			});
			chatMobs = sp.getServer().computeOnServer(ChatMobs::countLive);
			check(tamedAlive && chatMobs == 0, "clear_mobs kept the tamed llama and removed the rest (alive=" + tamedAlive + ", left=" + chatMobs + ")");
			note("PASS tamed chat mob kept by clear_mobs");

			// 5. A switched-off tier is refused (Cuebot refunds).
			m = mock.mark();
			mock.send("{\"cmd\":\"spawn\",\"tier\":\"boss\",\"viewer\":\"x\",\"redemptionId\":\"r3\"}");
			await(m, is("result", "redemptionId", "r3", "status", "refused", "reason", "tier_disabled"), 200, "boss refused");
			note("PASS boss tier refused while off");

			// 6. Bits: queued, then run one by one.
			m = mock.mark();
			mock.send("give tier=useful viewer=bitsA source=bits");
			mock.send("give tier=junk viewer=bitsB source=bits");
			await(m, is("result", "status", "queued", "viewer", "bitsA"), 200, "bits queued A");
			await(m, is("result", "status", "done", "viewer", "bitsA"), 400, "bits done A");
			await(m, is("result", "status", "done", "viewer", "bitsB"), 400, "bits done B");
			note("PASS bits queue (2 queued, 2 done)");

			// 7. Panic pause refuses channel points; bits wait.
			m = mock.mark();
			mock.send("pause viewer=mod");
			await(m, is("event", "event", "paused"), 200, "paused event");
			mock.send("{\"cmd\":\"feed\",\"viewer\":\"t\",\"redemptionId\":\"r4\"}");
			await(m, is("result", "redemptionId", "r4", "status", "refused", "reason", "paused"), 200, "refused while paused");
			mock.send("xp viewer=bitsC source=bits");
			await(m, is("result", "viewer", "bitsC", "status", "queued"), 200, "bits queued while paused");
			ctx.waitTicks(60);
			check(mock.since(m).stream().noneMatch(is("result", "viewer", "bitsC", "status", "done")), "bits effect held while paused");
			mock.send("resume viewer=mod");
			await(m, is("result", "viewer", "bitsC", "status", "done"), 400, "bits ran after resume");
			note("PASS pause/resume");

			// 8. Stat requests.
			m = mock.mark();
			mock.send("{\"cmd\":\"get\",\"key\":\"deaths\",\"reqId\":\"q1\"}");
			JsonObject st = await(m, is("stat", "reqId", "q1"), 200, "get deaths");
			check(st.get("value").getAsInt() == 0, "deaths = 0");
			note("PASS get key=deaths");

			// 9. Broken JSON from unescaped viewer text still works.
			sp.getServer().runCommand("give @a minecraft:iron_sword");
			ctx.waitTicks(5);
			sp.getServer().runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.getInventory().setSelectedSlot(findSword(p));
			});
			m = mock.mark();
			mock.send("{\"cmd\":\"rename_item\",\"viewer\":\"q\",\"redemptionId\":\"r5\",\"msg\":\"the \"best\" sword\"}");
			await(m, is("result", "redemptionId", "r5", "status", "done"), 200, "rename done");
			String name = sp.getServer().computeOnServer(s -> {
				var n = s.getPlayerList().getPlayers().getFirst().getMainHandItem().get(DataComponents.CUSTOM_NAME);
				return n == null ? "" : n.getString();
			});
			check(name.equals("the \"best\" sword"), "renamed to the \"best\" sword (got " + name + ")");
			note("PASS rename with unescaped quotes");

			// 10. Every effect runs without throwing.
			Set<String> skip = Set.of("tnt");
			Set<String> okFailures = Set.of("nothing_held", "nothing_damageable", "nothing_to_repair", "empty_message", "inventory_full", "no_safe_spot", "tier_disabled", "nothing_to_steal");
			List<String> bad = new ArrayList<>();
			for (Effect e : EffectRegistry.all()) {
				if (skip.contains(e.id())) continue;
				String extra = switch (e.id()) {
					case "title" -> " | hello from the test";
					case "spawn" -> " tier=medium";
					default -> "";
				};
				Outcome o = sp.getServer().computeOnServer(s -> {
					ChatLinkServer cs = ChatLink.active(s);
					Outcome r = cs.router.test(TolerantParser.parse(e.id() + " viewer=smoke" + extra));
					ServerPlayer p = cs.player();
					p.setHealth(p.getMaxHealth());
					p.resetFallDistance();
					p.setRemainingFireTicks(0);
					return r;
				});
				if (!o.ok() && !okFailures.contains(o.reason())) bad.add(e.id() + ":" + o.reason());
				note("  effect " + e.id() + " -> " + (o.ok() ? "ok: " + o.detail() : "refused: " + o.reason()));
				ctx.waitTicks(2);
			}
			check(bad.isEmpty(), "all effects ran (failed: " + bad + ")");
			ctx.waitTicks(40);
			sp.getServer().runOnServer(s -> {
				ChatMobs.clear(s);
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.removeAllEffects();
				p.setHealth(p.getMaxHealth());
			});
			ctx.takeScreenshot("chatlink-after-effects");
			note("PASS all " + EffectRegistry.all().size() + " effects (minus tnt)");

			// 11. Reconnect: drop the connection; the mod comes back and re-sends a full snapshot.
			m = mock.mark();
			mock.kick();
			await(m, is("stats", "scope", "full", "reason", "reconnect"), 20 * 20, "full stats after reconnect");
			note("PASS reconnect sends a full snapshot");

			// 12. Hardcore death, CHAT revive.
			m = mock.mark();
			sp.getServer().runCommand("kill @a");
			await(m, is("event", "event", "death"), 200, "death event");
			await(m, is("event", "event", "awaiting_revive"), 200, "awaiting_revive event");
			clickDeathScreen();
			ctx.waitTicks(20);
			check(gameMode(sp) == GameType.SPECTATOR, "spectating while waiting for revive");
			mock.send("{\"cmd\":\"revive\",\"viewer\":\"savior\",\"redemptionId\":\"r6\"}");
			await(m, is("result", "redemptionId", "r6", "status", "done"), 200, "revive done");
			await(m, is("event", "event", "revive", "mode", "chat"), 200, "revive event");
			ctx.waitTicks(10);
			check(gameMode(sp) == GameType.SURVIVAL, "survival after chat revive");
			note("PASS death + chat revive");

			// 12b. CHAT revive while still on the death screen: the mod presses respawn itself.
			ctx.waitTicks(20 * 6);
			m = mock.mark();
			sp.getServer().runCommand("kill @a");
			await(m, is("event", "event", "awaiting_revive"), 200, "awaiting_revive (death screen)");
			ctx.waitForScreen(DeathScreen.class);
			mock.send("{\"cmd\":\"revive\",\"viewer\":\"savior2\",\"redemptionId\":\"r7\"}");
			await(m, is("event", "event", "revive", "mode", "chat"), 200, "revive from the death screen");
			ctx.waitTicks(20);
			check(gameMode(sp) == GameType.SURVIVAL, "survival after revive from the death screen");
			check(ctx.computeOnClient(mc -> !(dev.chatlink.client.ClientCompat.screen(mc) instanceof DeathScreen)), "death screen closed");
			note("PASS chat revive straight from the death screen");

			// 13. IN_PLACE: death cancelled, counted.
			c.reviveMode = ChatLinkConfig.ReviveMode.IN_PLACE;
			ctx.waitTicks(20 * 6); // let the revive invulnerability end
			m = mock.mark();
			sp.getServer().runCommand("kill @a");
			JsonObject d2 = await(m, is("event", "event", "death"), 200, "death event (in place)");
			await(m, is("event", "event", "revive", "mode", "in_place"), 200, "in-place revive");
			check(d2.get("deaths").getAsInt() == 3, "deaths = 3 after in-place death (got " + d2.get("deaths") + ")");
			boolean alive = sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isAlive());
			check(alive, "alive after in-place revive");
			note("PASS death + revive in place");

			// 14. AUTO: respawn in survival.
			c.reviveMode = ChatLinkConfig.ReviveMode.AUTO;
			ctx.waitTicks(20 * 6);
			m = mock.mark();
			sp.getServer().runCommand("kill @a");
			await(m, is("event", "event", "death"), 200, "death event (auto)");
			clickDeathScreen();
			await(m, is("event", "event", "revive", "mode", "auto"), 200, "auto revive event");
			ctx.waitTicks(10);
			check(gameMode(sp) == GameType.SURVIVAL, "survival after auto respawn");
			JsonObject d3 = await(m, is("stats", "scope", "delta").and(o -> o.has("deaths")), 200, "deaths delta");
			check(d3.get("deaths").getAsInt() == 4, "deaths = 4 (got " + d3.get("deaths") + ")");
			note("PASS death + auto respawn, deaths counted");
			ctx.takeScreenshot("chatlink-end");
			m1 = mock.mark();
		}
		await(m1, is("event", "event", "world_closed"), 200, "world_closed event");
		note("PASS world_closed on leave");

		// 15. Regular survival: vanilla respawn, then a grace period before harmful effects.
		int ms = mock.mark();
		try (TestSingleplayerContext sp = ctx.worldBuilder()
			.adjustSettings(s -> {
				s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
				s.setName("ChatLink Survival");
			}).create()) {
			waitForChunks(sp);
			JsonObject full = await(ms, is("stats", "scope", "full", "in_world", "true"), 600, "full stats (survival)");
			check(!full.get("hardcore").getAsBoolean(), "world is not hardcore");
			c.graceReviveSeconds = 4; // shorter than the 8 s refund wait, so it runs instead of being refunded
			ctx.waitTicks(60); // join grace over
			int m = mock.mark();
			sp.getServer().runCommand("kill @a");
			await(m, is("event", "event", "death"), 200, "death event (survival)");
			ctx.waitForScreen(DeathScreen.class);
			ctx.waitTicks(40);
			ctx.clickScreenButton("deathScreen.respawn");
			ctx.waitTicks(20);
			check(gameMode(sp) == GameType.SURVIVAL, "survival after normal respawn");
			check(mock.since(m).stream().noneMatch(is("event", "event", "awaiting_revive")), "no awaiting_revive in survival");
			mock.send("{\"cmd\":\"spawn\",\"tier\":\"low\",\"viewer\":\"x\",\"redemptionId\":\"s1\"}");
			await(m, is("result", "redemptionId", "s1", "status", "accepted", "reason", "grace_respawn"), 200, "held by respawn grace");
			await(m, is("result", "redemptionId", "s1", "status", "done"), 20 * 20, "runs after the grace period");
			note("PASS survival: normal respawn, grace period, then effect");
		}
		note("ALL CHECKS PASSED");
	}

	/**
	 * Live mode (./gradlew runClientGameTest -PliveCuebot): connects to the real Cuebot on
	 * ws://127.0.0.1:9000/, opens a hardcore world and stays in it so Cuebot's test actions can be
	 * run against it from outside. Ends after chatlink.liveSeconds (default 180) real seconds.
	 */
	private void runLive() {
		ChatLinkRuntime rt = ChatLinkRuntime.get();
		ChatLinkConfig c = rt.config;
		c.serverUrl = "ws://127.0.0.1:9000/";
		c.reconnectSeconds = 5;
		c.graceJoinSeconds = 3;
		c.harmfulGapSeconds = 2;
		c.refundWaitSeconds = 15;
		c.waitWhileInMenus = false;
		rt.configChanged();
		long seconds = Long.getLong("chatlink.liveSeconds", 180);
		try (TestSingleplayerContext sp = ctx.worldBuilder()
			.adjustSettings(s -> {
				s.setGameMode(WorldCreationUiState.SelectedGameMode.HARDCORE);
				s.setName("ChatLink Live Test");
			}).create()) {
			waitForChunks(sp);
			// Things for the inventory tests to work with.
			sp.getServer().runCommand("give @a minecraft:iron_sword");
			sp.getServer().runCommand("give @a minecraft:bread 4");
			// Keep the test player alive through every Cuebot test (mobs, TNT, lightning).
			sp.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
			note("LIVE in world; Cuebot connection: " + rt.transport.state());
			long end = System.currentTimeMillis() + seconds * 1000L;
			int shot = 0;
			long nextShot = System.currentTimeMillis() + 30_000L;
			while (System.currentTimeMillis() < end) {
				ctx.waitTick();
				sleep();
				if (System.currentTimeMillis() >= nextShot) {
					ctx.takeScreenshot("chatlink-live-" + (++shot));
					nextShot += 30_000L;
				}
			}
			ctx.takeScreenshot("chatlink-live-end");
			note("LIVE done; connection: " + rt.transport.state());
		}
	}

	/** getConnection() in newer Fabric API test contexts, getClientLevel() in the 26.1 one. */
	private static void waitForChunks(TestSingleplayerContext sp) {
		for (String getter : new String[]{"getConnection", "getClientLevel"}) {
			try {
				Object target = TestSingleplayerContext.class.getMethod(getter).invoke(sp);
				java.lang.reflect.Method wait = target.getClass().getMethod("waitForChunksRender");
				wait.setAccessible(true);
				wait.invoke(target);
				return;
			} catch (NoSuchMethodException ignored) {
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no chunk wait method on " + sp.getClass());
	}

	private static int findSword(ServerPlayer p) {
		for (int i = 0; i < 9; i++) if (!p.getInventory().getItem(i).isEmpty() && p.getInventory().getItem(i).getItem().toString().contains("sword")) return i;
		return 0;
	}

	private GameType gameMode(TestSingleplayerContext sp) {
		return sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().gameMode());
	}

	private void clickDeathScreen() {
		ctx.waitForScreen(DeathScreen.class);
		ctx.waitTicks(40); // buttons unlock after a short delay
		ctx.clickScreenButton("deathScreen.spectate");
		ctx.waitTicks(20);
	}

	/** Waits by ticking the game (client game tests run in lockstep). */
	private JsonObject await(int from, Predicate<JsonObject> p, int maxTicks, String what) {
		for (int i = 0; i < maxTicks; i++) {
			for (JsonObject o : mock.since(from)) if (p.test(o)) return o;
			ctx.waitTick();
			if (i % 20 == 19) sleep(); // give the WebSocket threads real time too
		}
		for (JsonObject o : mock.since(from)) if (p.test(o)) return o;
		throw new AssertionError("Timed out waiting for " + what);
	}

	private static void sleep() {
		try {
			Thread.sleep(50);
		} catch (InterruptedException ignored) {
		}
	}

	private void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("FAILED: " + what);
	}

	private void note(String s) {
		notes.add(s);
		System.out.println("[ChatLinkTest] " + s);
	}
}
