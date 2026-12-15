package io.github.yungplant.ape.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BooleanSupplier;

/** Entry point called from the {@code ServerPlayerGameMode#destroyBlock} mixin. Server thread only. */
public final class MiningHandler {
	private MiningHandler() {
	}

	/**
	 * Wraps one vanilla {@code destroyBlock} call.
	 *
	 * <ol>
	 *     <li>Snapshot the tool and push a {@link MiningContext.Frame} so drops/experience of this block are routed.</li>
	 *     <li>Run the vanilla break (permission checks, loot with Fortune/Silk Touch, durability...).</li>
	 *     <li>If the block really broke and this is the block the player mined (not an area block), run Vein Miner /
	 *     Excavator, which break each extra block through this same method.</li>
	 * </ol>
	 */
	public static boolean destroyBlock(ServerPlayerGameMode gameMode, ServerPlayer player, ServerLevel level, BlockPos pos,
									   Direction face, BooleanSupplier vanillaDestroy) {
		BlockState before = level.getBlockState(pos);
		ItemStack toolSnapshot = player.getMainHandItem().copy();
		boolean areaBlock = MiningContext.inAreaOperation();

		MiningContext.push(MiningContext.Frame.create(player, level, pos, toolSnapshot, areaBlock));
		boolean broken;
		try {
			broken = vanillaDestroy.getAsBoolean();
		} finally {
			MiningContext.pop();
		}

		if (broken && !areaBlock && !before.isAir() && !level.getBlockState(pos).is(before.getBlock())) {
			AreaMiner.afterOriginBroken(gameMode, player, level, pos.immutable(), before, toolSnapshot, face);
		}
		return broken;
	}
}
