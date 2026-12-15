package io.github.yungplant.ape.mining;

import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.enchantment.ModEnchantments;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Block filters shared by Vein Miner and Excavator. */
public final class BlockMatchers {
	private BlockMatchers() {
	}

	/**
	 * Whether {@code state} matches an entry of a config list. Entries are block ids ({@code minecraft:stone}) or
	 * block tags ({@code #minecraft:base_stone_overworld}). Invalid entries are ignored.
	 */
	public static boolean matchesAny(BlockState state, List<String> entries) {
		if (entries.isEmpty()) {
			return false;
		}
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
		for (String entry : entries) {
			if (entry == null || entry.isBlank()) {
				continue;
			}
			String trimmed = entry.trim();
			if (trimmed.startsWith("#")) {
				Identifier tagId = Identifier.tryParse(trimmed.substring(1));
				if (tagId != null && state.is(TagKey.create(Registries.BLOCK, tagId))) {
					return true;
				}
			} else if (trimmed.equals(id)) {
				return true;
			}
		}
		return false;
	}

	/** Vein Miner may start on this block. */
	public static boolean isVeinMineable(BlockState state, ApeConfig config) {
		if (state.isAir() || state.hasBlockEntity() || matchesAny(state, config.veinMiner.excludedBlocks)) {
			return false;
		}
		return state.is(ModEnchantments.VEIN_MINEABLE) || matchesAny(state, config.veinMiner.additionalBlocks);
	}

	/**
	 * Ore "family" tags of a block, e.g. {@code #minecraft:iron_ores} or {@code #c:ores/iron}, used to treat
	 * Iron Ore and Deepslate Iron Ore as the same vein.
	 */
	public static Set<TagKey<Block>> oreFamilies(BlockState state) {
		return BuiltInRegistries.BLOCK.wrapAsHolder(state.getBlock()).tags()
			.filter(BlockMatchers::isOreFamilyTag)
			.collect(Collectors.toSet());
	}

	private static boolean isOreFamilyTag(TagKey<Block> tag) {
		Identifier id = tag.location();
		if (id.getNamespace().equals("minecraft")) {
			return id.getPath().endsWith("_ores");
		}
		return id.getNamespace().equals("c") && id.getPath().startsWith("ores/");
	}

	/** Whether {@code candidate} belongs to the same vein as the origin block. */
	public static boolean sameVein(BlockState origin, Set<TagKey<Block>> originFamilies, BlockState candidate, boolean matchVariants) {
		if (candidate.is(origin.getBlock())) {
			return true;
		}
		if (!matchVariants) {
			return false;
		}
		for (TagKey<Block> family : originFamilies) {
			if (candidate.is(family)) {
				return true;
			}
		}
		return false;
	}

	/** Blocks that Excavator is allowed to break, before the per-player checks. */
	public static boolean isExcavatable(BlockState state, ApeConfig config) {
		if (state.isAir() || !state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			return false;
		}
		if (state.is(ModEnchantments.EXCAVATOR_EXCLUDED) || matchesAny(state, config.excavator.excludedBlocks)) {
			return false;
		}
		return !(config.excavator.excludeBlockEntities && state.hasBlockEntity());
	}
}
