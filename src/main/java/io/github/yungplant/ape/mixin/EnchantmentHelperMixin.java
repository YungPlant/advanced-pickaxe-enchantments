package io.github.yungplant.ape.mixin;

import io.github.yungplant.ape.enchantment.ModEnchantments;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.stream.Stream;

@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
	/** Enchantments disabled in the configuration are not offered by the enchanting table or enchant-with-levels loot. */
	@ModifyVariable(method = "getAvailableEnchantmentResults", at = @At("HEAD"), argsOnly = true)
	private static Stream<Holder<Enchantment>> ape$hideDisabled(Stream<Holder<Enchantment>> source, int value, ItemStack itemStack) {
		return source.filter(ModEnchantments::isEnabled);
	}
}
