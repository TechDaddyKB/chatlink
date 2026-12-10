package dev.chatlink.server.effect;

import dev.chatlink.compat.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Spawning and tracking of entities chat creates. They carry entity tags (saved with the entity),
 * so the live-mob cap, "clear chat mobs" and kill attribution keep working after a reload.
 */
public final class ChatMobs {
	/**
	 * Hostile and passive mobs spawned by chat: counted by the cap and removed by clear, until the
	 * player tames one (then it's theirs; see {@link #isLiveChatMob}).
	 */
	public static final String TAG_MOB = "chatlink.mob";
	/** Pets and golems given by chat: never removed by clear. */
	public static final String TAG_GIFT = "chatlink.gift";
	/** Anything else chat caused (TNT, lightning): used to attribute damage. */
	public static final String TAG_CHAOS = "chatlink.chaos";
	public static final String VIEWER_PREFIX = "chatlink.viewer.";

	private ChatMobs() {
	}

	public static void tag(Entity e, String tag, String viewer) {
		e.addTag(tag);
		e.addTag(VIEWER_PREFIX + tagSafe(viewer));
	}

	/** Viewer who caused this entity (also follows projectiles to their owner), or null. */
	public static String viewerOf(Entity e) {
		if (e == null) return null;
		for (String t : Mc.tags(e)) {
			if (t.startsWith(VIEWER_PREFIX)) return t.substring(VIEWER_PREFIX.length());
		}
		return null;
	}

	public static boolean isChat(Entity e) {
		if (e == null) return false;
		var tags = Mc.tags(e);
		return (tags.contains(TAG_MOB) || tags.contains(TAG_CHAOS)) && !Mc.hasOwner(e);
	}

	public static <T extends Entity> List<T> spawn(EffectContext ctx, EntityType<T> type, int count, String tag, boolean targetPlayer) {
		List<T> out = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			BlockPos pos = spawnPos(ctx.level, ctx.player, type, ctx.cfg.spawnMinDistance, ctx.cfg.spawnMaxDistance, ctx.random);
			T e = type.spawn(ctx.level, pos, EntitySpawnReason.COMMAND);
			if (e == null) continue;
			tag(e, tag, ctx.viewer);
			if (ctx.cfg.feedbackNameTags) {
				e.setCustomName(Component.literal(ctx.viewer));
				e.setCustomNameVisible(true);
			}
			if (e instanceof Mob mob) {
				mob.setPersistenceRequired();
				if (targetPlayer) mob.setTarget(ctx.player);
			}
			out.add(e);
		}
		return out;
	}

	/** A living chat mob that still counts as chat's: not one the player has since tamed. */
	public static boolean isLiveChatMob(Entity e) {
		return e.isAlive() && Mc.tags(e).contains(TAG_MOB) && !Mc.hasOwner(e);
	}

	public static int countLive(MinecraftServer server) {
		int n = 0;
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				if (isLiveChatMob(e)) n++;
			}
		}
		return n;
	}

	public static int clear(MinecraftServer server) {
		List<Entity> doomed = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				if (e.isAlive() && isChat(e)) doomed.add(e);
			}
		}
		doomed.forEach(Entity::discard);
		return doomed.size();
	}

	/** A free spot near the player with solid ground, or the player's own position as last resort. */
	public static BlockPos spawnPos(ServerLevel level, ServerPlayer player, EntityType<?> type, int min, int max, RandomSource random) {
		BlockPos base = player.blockPosition();
		for (int attempt = 0; attempt < 24; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = min + random.nextDouble() * Math.max(0, max - min);
			int x = base.getX() + Mth.floor(Math.cos(angle) * dist);
			int z = base.getZ() + Mth.floor(Math.sin(angle) * dist);
			for (int dy = 4; dy >= -6; dy--) {
				BlockPos p = new BlockPos(x, base.getY() + dy, z);
				if (standable(level, p, type)) return p;
			}
		}
		return base;
	}

	/** A safe surface spot within {@code radius} blocks for a random teleport, or null. */
	public static BlockPos teleportPos(ServerLevel level, ServerPlayer player, int radius, RandomSource random) {
		BlockPos base = player.blockPosition();
		boolean ceiling = level.dimensionType().hasCeiling();
		for (int attempt = 0; attempt < 32; attempt++) {
			int x = base.getX() + random.nextInt(radius * 2 + 1) - radius;
			int z = base.getZ() + random.nextInt(radius * 2 + 1) - radius;
			if (!ceiling) {
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				BlockPos p = new BlockPos(x, y, z);
				if (standable(level, p, dev.chatlink.compat.Compat.<net.minecraft.world.entity.Entity>entity("player"))) return p;
			} else {
				for (int y = Math.min(base.getY() + 24, level.getMaxY() - 8); y > Math.max(level.getMinY() + 4, base.getY() - 32); y--) {
					BlockPos p = new BlockPos(x, y, z);
					if (standable(level, p, dev.chatlink.compat.Compat.<net.minecraft.world.entity.Entity>entity("player"))) return p;
				}
			}
		}
		return null;
	}

	private static boolean standable(ServerLevel level, BlockPos p, EntityType<?> type) {
		BlockPos below = p.below();
		if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) return false;
		if (!level.getFluidState(p).isEmpty() || !level.getFluidState(below).isEmpty()) return false;
		return level.noCollision(type.getSpawnAABB(p.getX() + 0.5, p.getY(), p.getZ() + 0.5));
	}

	public static Vec3 behind(ServerPlayer p, double dist) {
		Vec3 look = p.getLookAngle();
		return p.position().subtract(look.x * dist, 0, look.z * dist);
	}

	static String tagSafe(String viewer) {
		StringBuilder b = new StringBuilder();
		for (char c : viewer.toLowerCase(Locale.ROOT).toCharArray()) {
			if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') b.append(c);
			if (b.length() >= 32) break;
		}
		return b.isEmpty() ? "chat" : b.toString();
	}
}
