package io.github.yungplant.ape;

import com.mojang.brigadier.CommandDispatcher;
import io.github.yungplant.ape.config.ApeConfig;
import io.github.yungplant.ape.config.ConfigManager;
import io.github.yungplant.ape.mining.SoundThrottle;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AdvancedPickaxeEnchantments implements ModInitializer {
	public static final String MOD_ID = "advanced_pickaxe_enchantments";
	public static final Logger LOGGER = LoggerFactory.getLogger("AdvancedPickaxeEnchantments");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ConfigManager.loadOrDefault();
		// Re-read the file whenever a world/server starts so edits apply without restarting the game.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> ConfigManager.loadOrDefault());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SoundThrottle.forget(handler.getPlayer().getUUID()));
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
		LOGGER.info("Advanced Pickaxe Enchantments initialized");
	}

	private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("pickaxeenchants")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
			.executes(context -> {
				ApeConfig config = ConfigManager.get();
				context.getSource().sendSuccess(() -> Component.translatableWithFallback(
					"commands." + MOD_ID + ".info",
					"Auto Smelt: %s | Vein Miner: %s | Excavator: %s | Telekinesis: %s",
					onOff(config.autoSmelt.enabled), onOff(config.veinMiner.enabled),
					onOff(config.excavator.enabled), onOff(config.telekinesis.enabled)), false);
				return 1;
			})
			.then(Commands.literal("reload").executes(context -> {
				try {
					ConfigManager.load();
					context.getSource().sendSuccess(() -> Component.translatableWithFallback(
						"commands." + MOD_ID + ".reload.success",
						"Advanced Pickaxe Enchantments configuration reloaded."), true);
					return 1;
				} catch (Exception e) {
					LOGGER.error("Could not reload configuration", e);
					context.getSource().sendFailure(Component.translatableWithFallback(
						"commands." + MOD_ID + ".reload.failure",
						"Could not reload the configuration: %s", e.getMessage()));
					return 0;
				}
			})));
	}

	private static String onOff(boolean value) {
		return value ? "ON" : "OFF";
	}
}
