package io.github.yungplant.ape.mining;

import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.config.ConfigManager;
import io.github.yungplant.ape.enchantment.ModEnchantments;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Vein Miner and Excavator. Both only run on the logical server, after the player legitimately broke the first
 * block, and break every extra block through {@link ServerPlayerGameMode#destroyBlock(BlockPos)} so that all
 * vanilla and Fabric rules apply per block: tool requirements, adventure mode, game master blocks, protection mods
 * listening to {@code PlayerBlockBreakEvents.BEFORE}, drops, Fortune/Silk Touch loot, block experience, statistics,
 * hunger and durability.
 */
public final class AreaMiner {
	private static final int[][] FACE_NEIGHBOURS = {
		{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
	};
	private static final int[][] ALL_NEIGHBOURS;

	static {
		List<int[]> offsets = new ArrayList<>();
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (x != 0 || y != 0 || z != 0) {
						offsets.add(new int[]{x, y, z});
					}
				}
			}
		}
		ALL_NEIGHBOURS = offsets.toArray(new int[0][]);
	}

	private AreaMiner() {
	}

	public enum Mode {
		NONE, VEIN_MINER, EXCAVATOR
	}

	/** Decides which area effect (if any) applies to the block that was just broken. */
	public static Mode selectMode(ServerPlayer player, BlockState origin, ItemStack tool, ApeConfig config) {
		int veinLevel = config.veinMiner.enabled ? ModEnchantments.level(tool, ModEnchantments.VEIN_MINER) : 0;
		int excavatorLevel = config.excavator.enabled ? ModEnchantments.level(tool, ModEnchantments.EXCAVATOR) : 0;
		if (veinLevel > 0 && excavatorLevel > 0 && !config.compatibility.allowVeinMinerWithExcavator) {
			// Only the priority enchantment works when the combination is disabled.
			if (config.compatibility.veinMinerOverridesExcavator) {
				excavatorLevel = 0;
			} else {
				veinLevel = 0;
			}
		}

		boolean vein = veinLevel > 0
			&& isActive(config.veinMiner.activation, player)
			&& BlockMatchers.isVeinMineable(origin, config);
		boolean excavator = excavatorLevel > 0
			&& isActive(config.excavator.activation, player)
			&& BlockMatchers.isExcavatable(origin, config);

		if (vein && excavator) {
			return config.compatibility.veinMinerOverridesExcavator ? Mode.VEIN_MINER : Mode.EXCAVATOR;
		}
		if (vein) return Mode.VEIN_MINER;
		if (excavator) return Mode.EXCAVATOR;
		return Mode.NONE;
	}

	private static boolean isActive(ApeConfig.Activation activation, ServerPlayer player) {
		return switch (activation) {
			case ALWAYS -> true;
			case SNEAKING -> player.isShiftKeyDown();
			case NOT_SNEAKING -> !player.isShiftKeyDown();
		};
	}

	/**
	 * Called once the player broke {@code origin} (state {@code originState}) with {@code tool} (a copy of the tool as it
	 * was before breaking).
	 */
	public static void afterOriginBroken(ServerPlayerGameMode gameMode, ServerPlayer player, ServerLevel level, BlockPos origin,
										 BlockState originState, ItemStack tool, Direction face) {
		ApeConfig config = ConfigManager.get();
		Mode mode = selectMode(player, originState, tool, config);
		if (mode == Mode.NONE) {
			return;
		}
		// The origin must have been a legitimate harvest (correct tier of pickaxe), otherwise e.g. a wooden
		// pickaxe could vein mine diamonds without getting anything but still destroy them.
		if (!player.preventsBlockDrops() && !canHarvest(tool, originState)) {
			return;
		}

		List<BlockPos> targets;
		int level1Based;
		double costChance;
		BiPredicate<BlockPos, BlockState> filter;
		if (mode == Mode.VEIN_MINER) {
			level1Based = ModEnchantments.level(tool, ModEnchantments.VEIN_MINER);
			int maxBlocks = ApeConfig.forLevel(config.veinMiner.maxBlocksPerLevel, level1Based);
			int radius = ApeConfig.forLevel(config.veinMiner.maxRadiusPerLevel, level1Based);
			Set<TagKey<Block>> families = BlockMatchers.oreFamilies(originState);
			boolean variants = config.veinMiner.matchOreVariants;
			filter = (pos, state) -> BlockMatchers.sameVein(originState, families, state, variants)
				&& BlockMatchers.isVeinMineable(state, config);
			targets = findVein(level, origin, filter, maxBlocks - 1, radius, config.veinMiner.includeDiagonals);
			costChance = ApeConfig.forLevel(config.durability.veinMinerCostChancePerLevel, level1Based);
		} else {
			level1Based = ModEnchantments.level(tool, ModEnchantments.EXCAVATOR);
			float originHardness = originState.getDestroySpeed(level, origin);
			double maxHardness = originHardness + config.excavator.maxHardnessDifference;
			filter = (pos, state) -> BlockMatchers.isExcavatable(state, config) && state.getDestroySpeed(level, pos) <= maxHardness;
			targets = excavatorArea(origin, face, player.getDirection(), config.excavator.areaSize);
			costChance = ApeConfig.forLevel(config.durability.excavatorCostChancePerLevel, level1Based);
		}
		if (targets.isEmpty()) {
			return;
		}

		MiningContext.beginArea(new MiningContext.AreaOperation(config.durability.extraBlocksConsumeDurability, costChance));
		try {
			breakAll(gameMode, player, level, tool, targets, filter, config);
		} finally {
			MiningContext.endArea();
		}
	}

	private static void breakAll(ServerPlayerGameMode gameMode, ServerPlayer player, ServerLevel level, ItemStack originalTool,
								 List<BlockPos> targets, BiPredicate<BlockPos, BlockState> filter, ApeConfig config) {
		for (BlockPos pos : targets) {
			ItemStack current = player.getMainHandItem();
			// Stop if the pickaxe broke or was swapped.
			if (current.isEmpty() || !current.is(originalTool.getItem())) {
				return;
			}
			if (config.durability.preventToolBreaking && current.isDamageableItem()
				&& current.getMaxDamage() - current.getDamageValue() <= config.durability.minRemainingDurability) {
				return;
			}
			if (!level.isLoaded(pos) || !level.mayInteract(player, pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !filter.test(pos, state)) {
				continue;
			}
			if (state.getDestroySpeed(level, pos) < 0.0F) {
				continue; // unbreakable (bedrock, barriers...)
			}
			if (!player.preventsBlockDrops() && !canHarvest(current, state)) {
				continue; // never destroy something the pickaxe could not legitimately harvest
			}
			if (player.blockActionRestricted(level, pos, gameMode.getGameModeForPlayer())) {
				continue;
			}
			if (gameMode.destroyBlock(pos)) {
				// Break particles/sound for the miner; other players already receive them from playerWillDestroy.
				player.connection.send(new ClientboundLevelEventPacket(LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, pos, Block.getId(state), false));
			}
		}
	}

	/** Same rule as {@code Player#hasCorrectToolForDrops}, evaluated for a specific tool stack. */
	public static boolean canHarvest(ItemStack tool, BlockState state) {
		return !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
	}

	/**
	 * Breadth-first search of connected blocks, nearest first.
	 *
	 * @param maxExtra maximum number of blocks returned (the origin is not included)
	 * @param radius   maximum distance per axis from the origin
	 */
	public static List<BlockPos> findVein(ServerLevel level, BlockPos origin, BiPredicate<BlockPos, BlockState> filter, int maxExtra, int radius, boolean diagonals) {
		List<BlockPos> result = new ArrayList<>();
		if (maxExtra <= 0) {
			return result;
		}
		int[][] neighbours = diagonals ? ALL_NEIGHBOURS : FACE_NEIGHBOURS;
		// Upper bound on the positions we are willing to inspect: guarantees termination and bounded work per tick.
		int inspectionBudget = (maxExtra + 1) * neighbours.length;
		LongSet visited = new LongOpenHashSet();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		visited.add(origin.asLong());
		queue.add(origin);
		while (!queue.isEmpty()) {
			BlockPos current = queue.poll();
			for (int[] offset : neighbours) {
				BlockPos next = current.offset(offset[0], offset[1], offset[2]);
				if (!visited.add(next.asLong())) {
					continue;
				}
				if (visited.size() > inspectionBudget) {
					return result;
				}
				if (Math.abs(next.getX() - origin.getX()) > radius
					|| Math.abs(next.getY() - origin.getY()) > radius
					|| Math.abs(next.getZ() - origin.getZ()) > radius
					|| !level.isLoaded(next)) {
					continue;
				}
				if (filter.test(next, level.getBlockState(next))) {
					result.add(next);
					if (result.size() >= maxExtra) {
						return result;
					}
					queue.add(next);
				}
			}
		}
		return result;
	}

	/**
	 * Positions of a square area of side {@code size} centred on {@code origin}, lying on the plane of the mined face
	 * (the origin itself is excluded). On walls the area is vertical; on floors/ceilings it is horizontal and aligned
	 * with the direction the player faces.
	 */
	public static List<BlockPos> excavatorArea(BlockPos origin, Direction face, Direction playerFacing, int size) {
		Direction widthAxis;
		Direction heightAxis;
		if (face.getAxis() == Direction.Axis.Y) {
			Direction forward = playerFacing.getAxis().isHorizontal() ? playerFacing : Direction.NORTH;
			widthAxis = forward.getClockWise();
			heightAxis = forward;
		} else {
			widthAxis = face.getClockWise();
			heightAxis = Direction.UP;
		}
		int half = size / 2;
		List<BlockPos> result = new ArrayList<>();
		for (int a = -half; a <= half; a++) {
			for (int b = -half; b <= half; b++) {
				if (a == 0 && b == 0) {
					continue;
				}
				result.add(origin.relative(widthAxis, a).relative(heightAxis, b));
			}
		}
		result.sort(Comparator.comparingInt(pos -> pos.distManhattan(origin)));
		return result;
	}
}
