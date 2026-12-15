package io.github.yungplant.ape.test;

import io.github.yungplant.ape.enchantment.ModEnchantments;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/**
 * End-to-end test with a real game client (run by {@code ./gradlew runClientGameTest}): the client mines by holding
 * the attack button, so the whole path client input -> block break packets -> server enchantment logic ->
 * inventory sync back to the client is exercised, both in singleplayer and on a dedicated server.
 */
public class PickaxeEnchantmentsClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();
			checkClientData(context);
			mineWithClient(context, singleplayer.getServer(), singleplayer.getConnection(), "singleplayer");
		}

		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
			 TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			checkClientData(context);
			mineWithClient(context, server, connection, "dedicated_server");
		}
	}

	/** The enchantments are synced to the client registry and have readable names. */
	private static void checkClientData(ClientGameTestContext context) {
		List<ResourceKey<Enchantment>> keys = List.of(ModEnchantments.AUTO_SMELT, ModEnchantments.VEIN_MINER,
			ModEnchantments.EXCAVATOR, ModEnchantments.TELEKINESIS);
		for (ResourceKey<Enchantment> key : keys) {
			boolean synced = context.computeOnClient(client ->
				client.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).isPresent());
			check(synced, key + " is not in the client registry");
		}
		String name = context.computeOnClient(client -> I18n.get("enchantment.advanced_pickaxe_enchantments.vein_miner"));
		check("Vein Miner".equals(name), "missing translation, got " + name);
	}

	private static void mineWithClient(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, String name) {
		// --- Excavator + Auto Smelt + Telekinesis on a 3x3 stone wall
		BlockPos wallCenter = server.computeOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			ServerLevel level = player.level();
			player.setGameMode(GameType.SURVIVAL);
			player.getInventory().clearContent();
			BlockPos feet = player.blockPosition();
			BlockPos center = feet.south(3).above();
			for (int x = -2; x <= 2; x++) {
				for (int y = 0; y <= 3; y++) {
					for (int z = 1; z <= 5; z++) {
						level.setBlockAndUpdate(feet.offset(x, y, z), Blocks.AIR.defaultBlockState());
					}
				}
			}
			for (int x = -1; x <= 1; x++) {
				for (int y = -1; y <= 1; y++) {
					level.setBlockAndUpdate(center.offset(x, y, 0), Blocks.STONE.defaultBlockState());
				}
			}
			ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
			var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.EXCAVATOR), 1);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.AUTO_SMELT), 1);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.TELEKINESIS), 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			return center;
		});
		connection.waitForClientboundPackets();
		context.waitTicks(10);
		context.getInput().lookAt(wallCenter);
		context.waitTicks(2);
		context.takeScreenshot(name + "_before_excavator");
		// Hold the real attack key binding: the client mines the block and sends the vanilla block-break packets.
		context.getInput().holdKeyFor(options -> options.keyAttack, 30);
		connection.waitForServerboundPackets();
		connection.waitForClientboundPackets();
		context.waitTicks(10);

		int stoneLeft = server.computeOnServer(s -> {
			ServerLevel level = s.getPlayerList().getPlayers().getFirst().level();
			int count = 0;
			for (BlockPos pos : BlockPos.betweenClosed(wallCenter.offset(-1, -1, 0), wallCenter.offset(1, 1, 0))) {
				if (!level.getBlockState(pos).isAir()) {
					count++;
				}
			}
			return count;
		});
		check(stoneLeft == 0, name + ": the 3x3 wall was not fully excavated, blocks left: " + stoneLeft);
		int clientStone = context.computeOnClient(client -> client.player.getInventory().countItem(Items.STONE));
		check(clientStone == 9, name + ": client inventory should show 9 Stone (smelted, collected), got " + clientStone);
		context.takeScreenshot(name + "_excavator");

		// --- Vein Miner + Auto Smelt + Telekinesis on a gold vein
		BlockPos veinStart = server.computeOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			ServerLevel level = player.level();
			BlockPos start = player.blockPosition().south(3).above();
			for (int i = 0; i < 4; i++) {
				level.setBlockAndUpdate(start.south(i), Blocks.GOLD_ORE.defaultBlockState());
				level.setBlockAndUpdate(start.south(i).below(), Blocks.GOLD_ORE.defaultBlockState());
			}
			ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
			var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.VEIN_MINER), 2);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.AUTO_SMELT), 1);
			pick.enchant(enchantments.getOrThrow(ModEnchantments.TELEKINESIS), 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, pick);
			return start;
		});
		connection.waitForClientboundPackets();
		context.waitTicks(5);
		context.getInput().lookAt(veinStart);
		context.waitTicks(2);
		context.getInput().holdKeyFor(options -> options.keyAttack, 40);
		connection.waitForServerboundPackets();
		connection.waitForClientboundPackets();
		context.waitTicks(10);

		int clientGold = context.computeOnClient(client -> client.player.getInventory().countItem(Items.GOLD_INGOT));
		int clientRawGold = context.computeOnClient(client -> client.player.getInventory().countItem(Items.RAW_GOLD));
		check(clientGold == 8, name + ": client inventory should show 8 Gold Ingots from the vein, got " + clientGold);
		check(clientRawGold == 0, name + ": no Raw Gold expected, got " + clientRawGold);
		context.takeScreenshot(name + "_vein_miner");
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
