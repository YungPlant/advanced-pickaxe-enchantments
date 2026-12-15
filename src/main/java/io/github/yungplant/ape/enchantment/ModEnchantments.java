package io.github.yungplant.ape.enchantment;

import io.github.yungplant.ape.AdvancedPickaxeEnchantments;
import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.config.ConfigManager;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Block;

/**
 * Keys of the data-driven enchantments shipped in {@code data/advanced_pickaxe_enchantments/enchantment}.
 * The enchantments themselves are ordinary registry entries, so the enchanting table, anvil, enchanted books,
 * loot and librarian trades handle them exactly like vanilla enchantments.
 */
public final class ModEnchantments {
	public static final ResourceKey<Enchantment> AUTO_SMELT = key("auto_smelt");
	public static final ResourceKey<Enchantment> VEIN_MINER = key("vein_miner");
	public static final ResourceKey<Enchantment> EXCAVATOR = key("excavator");
	public static final ResourceKey<Enchantment> TELEKINESIS = key("telekinesis");

	/** Blocks that Vein Miner may start on. Includes #minecraft:ores, #c:ores and Ancient Debris by default. */
	public static final TagKey<Block> VEIN_MINEABLE = TagKey.create(Registries.BLOCK, AdvancedPickaxeEnchantments.id("vein_mineable"));
	/** Blocks that Excavator never breaks as part of the area. */
	public static final TagKey<Block> EXCAVATOR_EXCLUDED = TagKey.create(Registries.BLOCK, AdvancedPickaxeEnchantments.id("excavator_excluded"));

	private ModEnchantments() {
	}

	private static ResourceKey<Enchantment> key(String path) {
		return ResourceKey.create(Registries.ENCHANTMENT, AdvancedPickaxeEnchantments.id(path));
	}

	/** Level of the given enchantment on the stack, 0 when absent. Works for vanilla and modded keys alike. */
	public static int level(ItemStack stack, ResourceKey<Enchantment> key) {
		if (stack.isEmpty()) {
			return 0;
		}
		ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
			if (entry.getKey().is(key)) {
				return entry.getIntValue();
			}
		}
		return 0;
	}

	/** Whether the enchantment is enabled in the configuration (vanilla and other mods' enchantments always are). */
	public static boolean isEnabled(Holder<Enchantment> holder) {
		ApeConfig config = ConfigManager.get();
		if (holder.is(AUTO_SMELT)) return config.autoSmelt.enabled;
		if (holder.is(VEIN_MINER)) return config.veinMiner.enabled;
		if (holder.is(EXCAVATOR)) return config.excavator.enabled;
		if (holder.is(TELEKINESIS)) return config.telekinesis.enabled;
		return true;
	}
}
