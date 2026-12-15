package io.github.yungplant.ape.mining;

import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Plays at most one Telekinesis pickup sound per player per tick, even when a vein yields dozens of stacks. */
public final class SoundThrottle {
	private static final Map<UUID, Long> LAST_TICK = new ConcurrentHashMap<>();

	private SoundThrottle() {
	}

	static boolean tryPlay(ServerPlayer player) {
		long tick = player.level().getGameTime();
		Long previous = LAST_TICK.put(player.getUUID(), tick);
		return previous == null || previous != tick;
	}

	public static void forget(UUID player) {
		LAST_TICK.remove(player);
	}
}
