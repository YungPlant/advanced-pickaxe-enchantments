package io.github.yungplant.ape.mining;

import io.github.yungplant.ape.config.ConfigManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Smelts drops using the server's furnace ({@link RecipeType#SMELTING}) recipes, so every block or item that has a
 * smelting recipe (vanilla, datapack or modded) is supported without a hard-coded list.
 */
public final class AutoSmelter {
	private AutoSmelter() {
	}

	/**
	 * @param stacks     resulting stacks (the input itself when there is no recipe)
	 * @param experience furnace experience earned, already rounded like a furnace does
	 * @param smelted    whether a recipe was applied
	 */
	public record Result(List<ItemStack> stacks, int experience, boolean smelted) {
	}

	public static Result smelt(ServerLevel level, ItemStack stack) {
		if (stack.isEmpty() || isExcluded(stack)) {
			return new Result(List.of(stack), 0, false);
		}
		SingleRecipeInput input = new SingleRecipeInput(stack.copyWithCount(1));
		Optional<RecipeHolder<SmeltingRecipe>> recipe = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level);
		if (recipe.isEmpty()) {
			return new Result(List.of(stack), 0, false);
		}
		ItemStack single = recipe.get().value().assemble(input);
		if (single.isEmpty()) {
			return new Result(List.of(stack), 0, false);
		}

		int inputCount = stack.getCount();
		long total = (long) single.getCount() * inputCount;
		int maxStack = Math.max(1, single.getMaxStackSize());
		List<ItemStack> out = new ArrayList<>();
		while (total > 0) {
			int amount = (int) Math.min(maxStack, total);
			out.add(single.copyWithCount(amount));
			total -= amount;
		}

		int experience = 0;
		if (ConfigManager.get().autoSmelt.giveExperience) {
			float perItem = recipe.get().value().experience() * (float) ConfigManager.get().autoSmelt.experienceMultiplier;
			experience = furnaceExperience(level.getRandom(), inputCount, perItem);
		}
		return new Result(out, experience, true);
	}

	/**
	 * Exactly the rounding used by {@code AbstractFurnaceBlockEntity#createExperience}: the integer part is always
	 * awarded and the fractional part is awarded as one extra point with matching probability.
	 */
	public static int furnaceExperience(RandomSource random, int amount, float value) {
		float total = amount * value;
		int reward = Mth.floor(total);
		float fraction = Mth.frac(total);
		if (fraction != 0.0F && random.nextFloat() < fraction) {
			reward++;
		}
		return reward;
	}

	private static boolean isExcluded(ItemStack stack) {
		List<String> excluded = ConfigManager.get().autoSmelt.excludedItems;
		if (excluded.isEmpty()) {
			return false;
		}
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		return excluded.contains(id);
	}
}
