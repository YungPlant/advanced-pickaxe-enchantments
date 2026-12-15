package io.github.yungplant.ape.test;

import com.mojang.authlib.GameProfile;
import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.config.ConfigManager;
import io.github.yungplant.ape.enchantment.ModEnchantments;
import io.github.yungplant.ape.test.mixin.ExperienceOrbAccessor;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * In-world tests run on a real (headless) Minecraft 26.4 server by {@code ./gradlew runGameTest}.
 * Every test uses a real {@link ServerPlayer} in survival mode and breaks blocks through
 * {@code ServerPlayerGameMode#destroyBlock}, the exact server method used when a client breaks a block.
 */
public class PickaxeEnchantmentsGameTests {
	private static final float FACE_SOUTH = 0.0F; // yaw looking towards +Z
	private static final float FACE_NORTH = 180.0F;

	// ---------------------------------------------------------------- Auto Smelt

	@GameTest
	public void autoSmeltIronOreGivesIngot(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos ore = new BlockPos(1, 1, 3);
			h.setBlock(ore, Blocks.IRON_ORE);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1));
			h.assertTrue(player.gameMode.destroyBlock(h.absolutePos(ore)), "iron ore was not broken");
			h.assertBlockPresent(Blocks.AIR, ore);
			assertItems(h, Items.IRON_INGOT, 1);
			assertItems(h, Items.RAW_IRON, 0);
		});
	}

	@GameTest
	public void autoSmeltGivesExactFurnaceExperience(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			// Raw gold smelts with exactly 1.0 XP and gold ore drops no block XP: total must be exactly 1 per block.
			for (int x = 1; x <= 5; x++) {
				h.setBlock(new BlockPos(x, 1, 4), Blocks.GOLD_ORE);
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1));
			for (int x = 1; x <= 5; x++) {
				player.gameMode.destroyBlock(h.absolutePos(new BlockPos(x, 1, 4)));
			}
			assertItems(h, Items.GOLD_INGOT, 5);
			assertItems(h, Items.RAW_GOLD, 0);
			h.assertValueEqual(experience(h), 5, "auto smelt experience");
		});
	}

	@GameTest
	public void autoSmeltSandBecomesGlass(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos sand = new BlockPos(1, 1, 3);
			h.setBlock(sand.below(), Blocks.STONE);
			h.setBlock(sand, Blocks.SAND);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.IRON_PICKAXE, ModEnchantments.AUTO_SMELT, 1));
			player.gameMode.destroyBlock(h.absolutePos(sand));
			assertItems(h, Items.GLASS, 1);
			assertItems(h, Items.SAND, 0);
		});
	}

	@GameTest
	public void autoSmeltWithFortuneMultipliesIngots(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			int blocks = 0;
			for (int x = 1; x <= 6; x++) {
				for (int z = 3; z <= 6; z++) {
					h.setBlock(new BlockPos(x, 1, z), Blocks.IRON_ORE);
					blocks++;
				}
			}
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, Enchantments.FORTUNE, 3);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			for (int x = 1; x <= 6; x++) {
				for (int z = 3; z <= 6; z++) {
					player.gameMode.destroyBlock(h.absolutePos(new BlockPos(x, 1, z)));
				}
			}
			int ingots = countItems(h, Items.IRON_INGOT);
			assertItems(h, Items.RAW_IRON, 0);
			h.assertTrue(ingots > blocks, "Fortune III should yield more than " + blocks + " ingots, got " + ingots);
			h.assertTrue(ingots <= blocks * 4, "Fortune III cannot yield more than 4 per ore, got " + ingots);
		});
	}

	@GameTest
	public void silkTouchHasPriorityOverAutoSmelt(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos ore = new BlockPos(1, 1, 3);
			h.setBlock(ore, Blocks.IRON_ORE);
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, Enchantments.SILK_TOUCH, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(ore));
			assertItems(h, Items.IRON_ORE, 1);
			assertItems(h, Items.IRON_INGOT, 0);
			h.assertValueEqual(experience(h), 0, "silk touch experience");
		});
	}

	@GameTest
	public void silkTouchSmeltModeSmeltsSilkDrops(GameTestHelper h) {
		withConfig(c -> c.compatibility.autoSmeltWithSilkTouch = ApeConfig.SilkTouchMode.SMELT_SILK_TOUCH_DROPS, () ->
			withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
				BlockPos ore = new BlockPos(1, 1, 3);
				h.setBlock(ore, Blocks.IRON_ORE);
				ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
				enchant(h, pick, Enchantments.SILK_TOUCH, 1);
				player.setItemInHand(InteractionHand.MAIN_HAND, pick);
				player.gameMode.destroyBlock(h.absolutePos(ore));
				// Iron Ore itself has a smelting recipe -> Iron Ingot.
				assertItems(h, Items.IRON_INGOT, 1);
				assertItems(h, Items.IRON_ORE, 0);
			}));
	}

	@GameTest
	public void disabledAutoSmeltDoesNothing(GameTestHelper h) {
		withConfig(c -> c.autoSmelt.enabled = false, () ->
			withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
				BlockPos ore = new BlockPos(1, 1, 3);
				h.setBlock(ore, Blocks.IRON_ORE);
				player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1));
				player.gameMode.destroyBlock(h.absolutePos(ore));
				assertItems(h, Items.RAW_IRON, 1);
				assertItems(h, Items.IRON_INGOT, 0);
			}));
	}

	@GameTest
	public void wrongToolTierGivesNothing(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos ore = new BlockPos(1, 1, 3);
			h.setBlock(ore, Blocks.DIAMOND_ORE);
			h.setBlock(ore.east(), Blocks.DIAMOND_ORE);
			ItemStack pick = pickaxe(h, Items.WOODEN_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, ModEnchantments.VEIN_MINER, 3);
			enchant(h, pick, ModEnchantments.TELEKINESIS, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(ore));
			// Vanilla rule: wrong tier breaks the block without drops. Vein Miner must not spread.
			h.assertBlockPresent(Blocks.DIAMOND_ORE, ore.east());
			assertItems(h, Items.DIAMOND, 0);
			h.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "no diamonds expected");
		});
	}

	// ---------------------------------------------------------------- Telekinesis

	@GameTest
	public void telekinesisPutsDropsInInventory(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos ore = new BlockPos(1, 1, 3);
			h.setBlock(ore, Blocks.IRON_ORE);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.TELEKINESIS, 1));
			player.gameMode.destroyBlock(h.absolutePos(ore));
			h.assertValueEqual(player.getInventory().countItem(Items.RAW_IRON), 1, "raw iron in inventory");
			assertItems(h, Items.RAW_IRON, 0);
		});
	}

	@GameTest
	public void telekinesisOverflowDropsOnGround(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.TELEKINESIS, 1));
			int selected = player.getInventory().getSelectedSlot();
			for (int slot = 0; slot < 36; slot++) {
				if (slot != selected) {
					player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
				}
			}
			int partialSlot = selected == 0 ? 1 : 0;
			player.getInventory().setItem(partialSlot, new ItemStack(Items.RAW_IRON, 63));

			BlockPos first = new BlockPos(1, 1, 3);
			BlockPos second = new BlockPos(2, 1, 3);
			h.setBlock(first, Blocks.IRON_ORE);
			h.setBlock(second, Blocks.IRON_ORE);
			player.gameMode.destroyBlock(h.absolutePos(first));
			// The single raw iron fits into the partial stack.
			h.assertValueEqual(player.getInventory().getItem(partialSlot).getCount(), 64, "partial stack filled");
			assertItems(h, Items.RAW_IRON, 0);
			player.gameMode.destroyBlock(h.absolutePos(second));
			// Inventory is now full: the drop must be on the ground, not deleted.
			assertItems(h, Items.RAW_IRON, 1);
			h.assertValueEqual(player.getInventory().countItem(Items.RAW_IRON), 64, "raw iron in inventory");
		});
	}

	@GameTest
	public void telekinesisWithAutoSmelt(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, player -> {
			BlockPos ore = new BlockPos(1, 1, 3);
			h.setBlock(ore, Blocks.GOLD_ORE);
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.TELEKINESIS, 1);
			enchant(h, pick, ModEnchantments.AUTO_SMELT, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(ore));
			h.assertValueEqual(player.getInventory().countItem(Items.GOLD_INGOT), 1, "gold ingot in inventory");
			assertItems(h, Items.GOLD_INGOT, 0);
			assertItems(h, Items.RAW_GOLD, 0);
			h.assertValueEqual(experience(h), 1, "experience");
			// Experience orbs are created at the player (Telekinesis collectExperience).
			List<ExperienceOrb> orbs = h.getEntities(EntityTypes.EXPERIENCE_ORB);
			for (ExperienceOrb orb : orbs) {
				h.assertTrue(orb.position().distanceTo(player.position()) < 1.0, "orb should be at the player");
			}
		});
	}

	@GameTest
	public void telekinesisDoesNotAffectOtherPlayers(GameTestHelper h) {
		withPlayer(h, new BlockPos(1, 1, 1), FACE_SOUTH, 0, miner ->
			withPlayer(h, new BlockPos(5, 1, 1), FACE_SOUTH, 0, other -> {
				BlockPos ore = new BlockPos(1, 1, 3);
				h.setBlock(ore, Blocks.IRON_ORE);
				miner.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.TELEKINESIS, 1));
				miner.gameMode.destroyBlock(h.absolutePos(ore));
				h.assertValueEqual(miner.getInventory().countItem(Items.RAW_IRON), 1, "miner raw iron");
				h.assertValueEqual(other.getInventory().countItem(Items.RAW_IRON), 0, "other player raw iron");
			}));
	}

	// ---------------------------------------------------------------- Vein Miner

	@GameTest
	public void veinMinerBreaksConnectedOresOnly(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.IRON_ORE, new BlockPos(1, 1, 3), new BlockPos(3, 3, 3)); // 9 connected ores
			BlockPos isolated = new BlockPos(6, 1, 6);
			BlockPos coal = new BlockPos(4, 2, 3);
			BlockPos stone = new BlockPos(2, 2, 4);
			h.setBlock(isolated, Blocks.IRON_ORE);
			h.setBlock(coal, Blocks.COAL_ORE);
			h.setBlock(stone, Blocks.STONE);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 1));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 2, 3)));
			h.assertBlockPresent(Blocks.AIR, new BlockPos(1, 1, 3), new BlockPos(3, 3, 3));
			h.assertBlockPresent(Blocks.IRON_ORE, isolated);
			h.assertBlockPresent(Blocks.COAL_ORE, coal);
			h.assertBlockPresent(Blocks.STONE, stone);
			assertItems(h, Items.RAW_IRON, 9);
			assertItems(h, Items.COAL, 0);
		});
	}

	@GameTest
	public void veinMinerRespectsLevelLimits(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 6, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 3, 4)); // 48 ores
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 1));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 1)));
			h.assertValueEqual(countBlocks(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 3, 4)), 48 - 16,
				"ores left after Vein Miner I (16 blocks)");
			assertItems(h, Items.RAW_IRON, 16);
		});
	}

	@GameTest
	public void veinMinerThreeClearsLargeVein(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 6, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 3, 4)); // 48 ores
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 3));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 1)));
			h.assertValueEqual(countBlocks(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 3, 4)), 0, "ores left");
			assertItems(h, Items.RAW_IRON, 48);
		});
	}

	@GameTest
	public void veinMinerMatchesDeepslateVariants(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			h.setBlock(new BlockPos(1, 1, 3), Blocks.IRON_ORE);
			h.setBlock(new BlockPos(2, 1, 3), Blocks.DEEPSLATE_IRON_ORE);
			h.setBlock(new BlockPos(3, 1, 3), Blocks.IRON_ORE);
			h.setBlock(new BlockPos(4, 1, 3), Blocks.DEEPSLATE_IRON_ORE);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 1));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 3)));
			h.assertBlockPresent(Blocks.AIR, new BlockPos(1, 1, 3), new BlockPos(4, 1, 3));
			assertItems(h, Items.RAW_IRON, 4);
		});
	}

	@GameTest
	public void veinMinerDisabledWhileSneaking(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.IRON_ORE, new BlockPos(1, 1, 3), new BlockPos(3, 1, 3));
			player.setShiftKeyDown(true);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 3));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 3)));
			h.assertBlockPresent(Blocks.IRON_ORE, new BlockPos(2, 1, 3), new BlockPos(3, 1, 3));
			assertItems(h, Items.RAW_IRON, 1);
		});
	}

	@GameTest
	public void veinMinerIgnoresNonOres(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(1, 1, 3), new BlockPos(3, 1, 3));
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.VEIN_MINER, 3));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 3)));
			h.assertBlockPresent(Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(3, 1, 3));
		});
	}

	// ---------------------------------------------------------------- Excavator

	@GameTest
	public void excavatorBreaksWallAndSkipsProtectedBlocks(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
			BlockPos chest = new BlockPos(2, 1, 3);
			BlockPos obsidian = new BlockPos(4, 3, 3);
			BlockPos behind = new BlockPos(3, 2, 4);
			BlockPos outside = new BlockPos(5, 2, 3);
			h.setBlock(chest, Blocks.CHEST);
			h.setBlock(obsidian, Blocks.OBSIDIAN);
			h.setBlock(behind, Blocks.STONE);
			h.setBlock(outside, Blocks.STONE);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			h.assertBlockPresent(Blocks.CHEST, chest);
			h.assertBlockPresent(Blocks.OBSIDIAN, obsidian);
			h.assertBlockPresent(Blocks.STONE, behind);
			h.assertBlockPresent(Blocks.STONE, outside);
			h.assertValueEqual(countBlocks(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3)), 0, "stone left in wall");
			assertItems(h, Items.COBBLESTONE, 7);
		});
	}

	@GameTest
	public void excavatorFloorIsHorizontal(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 3, 3), FACE_SOUTH, 90.0F, player -> {
			fill(h, Blocks.STONE, new BlockPos(1, 1, 1), new BlockPos(5, 2, 5));
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1));
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			h.assertBlockPresent(Blocks.AIR, new BlockPos(2, 2, 2), new BlockPos(4, 2, 4));
			h.assertBlockPresent(Blocks.STONE, new BlockPos(1, 1, 1), new BlockPos(5, 1, 5));
			h.assertBlockPresent(Blocks.STONE, new BlockPos(1, 2, 1));
			assertItems(h, Items.COBBLESTONE, 9);
		});
	}

	@GameTest
	public void excavatorUsesFaceFromBlockBreakPacket(GameTestHelper h) {
		// Creative player using the real packet handler: looking horizontally but hitting the TOP face of the floor,
		// so the area must be horizontal (the captured face is used, not the look direction).
		withPlayer(h, new BlockPos(3, 3, 1), FACE_SOUTH, 0, player -> {
			player.setGameMode(GameType.CREATIVE);
			fill(h, Blocks.STONE, new BlockPos(1, 1, 1), new BlockPos(5, 3, 5));
			fill(h, Blocks.AIR, new BlockPos(1, 3, 1), new BlockPos(5, 3, 5));
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1));
			player.gameMode.handleBlockBreakAction(h.absolutePos(new BlockPos(3, 2, 3)),
				ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.UP, h.getLevel().getMaxY(), 0);
			h.assertBlockPresent(Blocks.AIR, new BlockPos(2, 2, 2), new BlockPos(4, 2, 4));
			h.assertBlockPresent(Blocks.STONE, new BlockPos(3, 1, 3));
		});
	}

	@GameTest
	public void excavatorConsumesDurabilityPerBlock(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			h.assertValueEqual(player.getMainHandItem().getDamageValue(), 9, "durability used for 9 blocks");
		});
	}

	@GameTest
	public void excavatorStopsBeforeToolBreaks(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1);
			pick.setDamageValue(pick.getMaxDamage() - 3);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			h.assertTrue(player.getMainHandItem().is(Items.DIAMOND_PICKAXE), "pickaxe must not break");
			h.assertValueEqual(player.getMainHandItem().getMaxDamage() - player.getMainHandItem().getDamageValue(), 1, "remaining durability");
			h.assertValueEqual(countBlocks(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3)), 7, "stone left");
		});
	}

	@GameTest
	public void excavatorWithoutExtraDurabilityCost(GameTestHelper h) {
		withConfig(c -> c.durability.extraBlocksConsumeDurability = false, () ->
			withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
				fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
				player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 3));
				player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
				h.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "only the mined block costs durability");
				assertItems(h, Items.COBBLESTONE, 9);
			}));
	}

	@GameTest
	public void excavatorConfigurableAreaSize(GameTestHelper h) {
		withConfig(c -> c.excavator.areaSize = 5, () ->
			withPlayer(h, new BlockPos(3, 3, 0), FACE_SOUTH, 0, player -> {
				fill(h, Blocks.STONE, new BlockPos(1, 1, 3), new BlockPos(5, 5, 3));
				player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 1));
				player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 3, 3)));
				h.assertValueEqual(countBlocks(h, Blocks.STONE, new BlockPos(1, 1, 3), new BlockPos(5, 5, 3)), 0, "5x5 cleared");
				assertItems(h, Items.COBBLESTONE, 25);
			}));
	}

	// ---------------------------------------------------------------- Combinations

	@GameTest
	public void excavatorAutoSmeltTelekinesisNoDuplicates(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.EXCAVATOR, 2);
			enchant(h, pick, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, ModEnchantments.TELEKINESIS, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			// Stone drops Cobblestone, which smelts back into Stone: exactly one per block, all in the inventory.
			h.assertValueEqual(player.getInventory().countItem(Items.STONE), 9, "stone in inventory");
			h.assertValueEqual(player.getInventory().countItem(Items.COBBLESTONE), 0, "cobblestone in inventory");
			assertItems(h, Items.STONE, 0);
			assertItems(h, Items.COBBLESTONE, 0);
			int xp = experience(h);
			h.assertTrue(xp >= 0 && xp <= 9, "0.1 XP per stone, 9 blocks: got " + xp);
		});
	}

	@GameTest
	public void allFourEnchantmentsOnOneVein(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 1, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.GOLD_ORE, new BlockPos(1, 1, 3), new BlockPos(5, 1, 3)); // 5 gold ores
			fill(h, Blocks.STONE, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3));    // stone above must survive
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, ModEnchantments.VEIN_MINER, 3);
			enchant(h, pick, ModEnchantments.EXCAVATOR, 3);
			enchant(h, pick, ModEnchantments.TELEKINESIS, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 3)));
			// Vein Miner has priority on ores: the vein is mined, the stone around is not excavated.
			h.assertBlockPresent(Blocks.AIR, new BlockPos(1, 1, 3), new BlockPos(5, 1, 3));
			h.assertBlockPresent(Blocks.STONE, new BlockPos(1, 2, 3), new BlockPos(5, 2, 3));
			h.assertValueEqual(player.getInventory().countItem(Items.GOLD_INGOT), 5, "gold ingots in inventory");
			h.assertValueEqual(player.getInventory().countItem(Items.RAW_GOLD), 0, "raw gold in inventory");
			assertItems(h, Items.GOLD_INGOT, 0);
			h.assertValueEqual(experience(h), 5, "experience (1.0 per raw gold, exactly once per block)");
			h.assertValueEqual(player.getMainHandItem().getDamageValue(), 5, "durability for 5 blocks");
		});
	}

	@GameTest
	public void allFourEnchantmentsExcavateStone(GameTestHelper h) {
		withPlayer(h, new BlockPos(3, 1, 1), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.STONE, new BlockPos(2, 1, 3), new BlockPos(4, 3, 3));
			h.setBlock(new BlockPos(2, 1, 3), Blocks.IRON_ORE);
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, ModEnchantments.VEIN_MINER, 3);
			enchant(h, pick, ModEnchantments.EXCAVATOR, 1);
			enchant(h, pick, ModEnchantments.TELEKINESIS, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			// Mining stone: Excavator applies (Vein Miner only works on ores); the ore inside the area is smelted too.
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 2, 3)));
			h.assertValueEqual(player.getInventory().countItem(Items.STONE), 8, "stone in inventory");
			h.assertValueEqual(player.getInventory().countItem(Items.IRON_INGOT), 1, "iron ingot in inventory");
			assertItems(h, Items.STONE, 0);
			assertItems(h, Items.IRON_INGOT, 0);
		});
	}

	@GameTest
	public void veinMinerWithFortuneAndAutoSmelt(GameTestHelper h) {
		withPlayer(h, new BlockPos(0, 6, 0), FACE_SOUTH, 0, player -> {
			fill(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 1, 5)); // 20 ores
			ItemStack pick = pickaxe(h, Items.DIAMOND_PICKAXE, ModEnchantments.AUTO_SMELT, 1);
			enchant(h, pick, ModEnchantments.VEIN_MINER, 3);
			enchant(h, pick, Enchantments.FORTUNE, 3);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			player.gameMode.destroyBlock(h.absolutePos(new BlockPos(1, 1, 1)));
			h.assertValueEqual(countBlocks(h, Blocks.IRON_ORE, new BlockPos(1, 1, 1), new BlockPos(4, 1, 5)), 0, "ores left");
			int ingots = countItems(h, Items.IRON_INGOT);
			assertItems(h, Items.RAW_IRON, 0);
			h.assertTrue(ingots > 20 && ingots <= 80, "Fortune III on 20 ores should give 21..80 ingots, got " + ingots);
		});
	}

	@GameTest
	public void disabledEnchantmentsAreNotOfferedByTable(GameTestHelper h) {
		Holder<Enchantment> autoSmelt = holder(h, ModEnchantments.AUTO_SMELT);
		withConfig(c -> c.autoSmelt.enabled = false, () -> {
			List<EnchantmentInstance> offers = EnchantmentHelper.getAvailableEnchantmentResults(30, new ItemStack(Items.DIAMOND_PICKAXE),
				Stream.of(autoSmelt, holder(h, ModEnchantments.TELEKINESIS)));
			h.assertTrue(offers.stream().noneMatch(e -> e.enchantment().is(ModEnchantments.AUTO_SMELT)), "disabled Auto Smelt was offered");
			h.assertTrue(offers.stream().anyMatch(e -> e.enchantment().is(ModEnchantments.TELEKINESIS)), "Telekinesis should be offered");
		});
		List<EnchantmentInstance> offers = EnchantmentHelper.getAvailableEnchantmentResults(30, new ItemStack(Items.DIAMOND_PICKAXE), Stream.of(autoSmelt));
		h.assertTrue(offers.stream().anyMatch(e -> e.enchantment().is(ModEnchantments.AUTO_SMELT)), "Auto Smelt should be offered when enabled");
		h.succeed();
	}

	@GameTest
	public void enchantmentsAreRegisteredAndTradeable(GameTestHelper h) {
		var registry = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		for (ResourceKey<Enchantment> key : List.of(ModEnchantments.AUTO_SMELT, ModEnchantments.VEIN_MINER, ModEnchantments.EXCAVATOR, ModEnchantments.TELEKINESIS)) {
			Holder.Reference<Enchantment> holder = registry.getOrThrow(key);
			h.assertTrue(holder.is(net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE), key + " not in enchanting table tag");
			h.assertTrue(holder.is(net.minecraft.tags.EnchantmentTags.TRADEABLE), key + " not tradeable");
			h.assertTrue(holder.value().canEnchant(new ItemStack(Items.NETHERITE_PICKAXE)), key + " cannot enchant a pickaxe");
			h.assertFalse(holder.value().canEnchant(new ItemStack(Items.DIAMOND_SHOVEL)), key + " must not apply to shovels");
		}
		h.assertValueEqual(registry.getOrThrow(ModEnchantments.VEIN_MINER).value().getMaxLevel(), 3, "Vein Miner max level");
		h.assertValueEqual(registry.getOrThrow(ModEnchantments.EXCAVATOR).value().getMaxLevel(), 3, "Excavator max level");
		h.assertValueEqual(registry.getOrThrow(ModEnchantments.AUTO_SMELT).value().getMaxLevel(), 1, "Auto Smelt max level");
		h.assertValueEqual(registry.getOrThrow(ModEnchantments.TELEKINESIS).value().getMaxLevel(), 1, "Telekinesis max level");
		h.succeed();
	}

	// ---------------------------------------------------------------- helpers

	/** Runs {@code body} with a fresh survival player, then removes the player and succeeds the test. */
	private static void withPlayer(GameTestHelper h, BlockPos standAt, float yaw, float pitch, Consumer<ServerPlayer> body) {
		ServerPlayer player = createPlayer(h, standAt, yaw, pitch);
		int depth = PLAYER_DEPTH.get();
		PLAYER_DEPTH.set(depth + 1);
		try {
			body.accept(player);
		} finally {
			PLAYER_DEPTH.set(depth);
			h.getLevel().getServer().getPlayerList().remove(player);
		}
		if (depth == 0) {
			h.succeed();
		}
	}

	private static final ThreadLocal<Integer> PLAYER_DEPTH = ThreadLocal.withInitial(() -> 0);

	private static ServerPlayer createPlayer(GameTestHelper h, BlockPos standAt, float yaw, float pitch) {
		MinecraftServer server = h.getLevel().getServer();
		String name = ("ape_test" + UUID.randomUUID().toString().replace("-", "")).substring(0, 16);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		Vec3 pos = Vec3.atBottomCenterOf(h.absolutePos(standAt));
		player.snapTo(pos.x, pos.y, pos.z, yaw, pitch);
		player.setYHeadRot(yaw);
		return player;
	}

	private static void withConfig(Consumer<ApeConfig> change, Runnable body) {
		ApeConfig previous = ConfigManager.get();
		ApeConfig modified = new ApeConfig();
		change.accept(modified);
		ConfigManager.set(modified);
		try {
			body.run();
		} finally {
			ConfigManager.set(previous);
		}
	}

	private static Holder<Enchantment> holder(GameTestHelper h, ResourceKey<Enchantment> key) {
		return h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}

	private static ItemStack pickaxe(GameTestHelper h, Item item, ResourceKey<Enchantment> key, int level) {
		ItemStack stack = new ItemStack(item);
		enchant(h, stack, key, level);
		return stack;
	}

	private static void enchant(GameTestHelper h, ItemStack stack, ResourceKey<Enchantment> key, int level) {
		stack.enchant(holder(h, key), level);
	}

	private static void fill(GameTestHelper h, Block block, BlockPos from, BlockPos to) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			h.setBlock(pos, block);
		}
	}

	private static int countBlocks(GameTestHelper h, Block block, BlockPos from, BlockPos to) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			if (h.getBlockState(pos).is(block)) {
				count++;
			}
		}
		return count;
	}

	private static int countItems(GameTestHelper h, Item item) {
		int count = 0;
		for (ItemEntity entity : h.getEntities(EntityTypes.ITEM)) {
			if (entity.getItem().is(item)) {
				count += entity.getItem().getCount();
			}
		}
		return count;
	}

	private static void assertItems(GameTestHelper h, Item item, int expected) {
		h.assertValueEqual(countItems(h, item), expected, "dropped " + item);
	}

	private static int experience(GameTestHelper h) {
		int total = 0;
		for (ExperienceOrb orb : h.getEntities(EntityTypes.EXPERIENCE_ORB)) {
			total += orb.getValue() * ((ExperienceOrbAccessor) orb).ape$getCount();
		}
		return total;
	}
}
