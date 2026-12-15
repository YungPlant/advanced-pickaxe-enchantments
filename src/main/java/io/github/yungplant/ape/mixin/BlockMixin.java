package io.github.yungplant.ape.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.yungplant.ape.mining.DropProcessor;
import io.github.yungplant.ape.mining.MiningContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Block.class)
public abstract class BlockMixin {
	/**
	 * Every block drop (loot table result, after Fortune / Silk Touch) goes through this method. Drops of the block a
	 * player is breaking with our enchantments are smelted and/or inserted into the inventory; whatever remains is
	 * handed back to the vanilla method, so each stack is dropped at most once.
	 */
	@WrapMethod(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V")
	private static void ape$routeDrop(Level level, BlockPos pos, ItemStack stack, Operation<Void> original) {
		MiningContext.Frame frame = MiningContext.forDrop(level, pos);
		if (frame == null || !frame.hasEffects() || stack.isEmpty() || !(level instanceof ServerLevel serverLevel)
			|| !serverLevel.getGameRules().get(GameRules.BLOCK_DROPS)) {
			original.call(level, pos, stack);
			return;
		}
		DropProcessor.process(frame, serverLevel, pos, stack, leftover -> original.call(level, pos, leftover));
	}

	/** Block experience (ores, sculk...) appears at the player when Telekinesis collects experience. */
	@WrapMethod(method = "popExperience")
	private void ape$routeExperience(ServerLevel level, BlockPos pos, int amount, Operation<Void> original) {
		MiningContext.Frame frame = MiningContext.forDrop(level, pos);
		if (frame == null || !frame.telekinesis() || !level.getGameRules().get(GameRules.BLOCK_DROPS)) {
			original.call(level, pos, amount);
			return;
		}
		ExperienceOrb.award(level, DropProcessor.experiencePosition(frame, pos), amount);
	}
}
