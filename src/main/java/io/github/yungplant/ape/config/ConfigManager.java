package io.github.yungplant.ape.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import io.github.yungplant.ape.AdvancedPickaxeEnchantments;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads and saves the server-side configuration. The configuration is only read on the logical
 * server, so in multiplayer the server's file is authoritative and clients cannot change behaviour.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static volatile ApeConfig config = new ApeConfig().validate();

	private ConfigManager() {
	}

	public static ApeConfig get() {
		return config;
	}

	/** Replaces the active configuration (used by tests); the value is validated first. */
	public static void set(ApeConfig newConfig) {
		config = newConfig.validate();
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve(AdvancedPickaxeEnchantments.MOD_ID + ".json");
	}

	/**
	 * Loads the file, creating it with defaults when missing. Missing keys are filled with defaults and the
	 * normalized file is written back, so new options appear automatically after updates.
	 *
	 * @throws IOException        if the file cannot be read or written
	 * @throws JsonParseException if the file is not valid JSON; the previous configuration stays active
	 */
	public static ApeConfig load() throws IOException {
		Path file = path();
		ApeConfig loaded;
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				loaded = GSON.fromJson(reader, ApeConfig.class);
			}
			if (loaded == null) {
				loaded = new ApeConfig();
			}
		} else {
			loaded = new ApeConfig();
		}
		loaded.validate();
		save(loaded);
		config = loaded;
		return loaded;
	}

	/** Loads the configuration, logging (instead of throwing) on failure and keeping defaults. */
	public static void loadOrDefault() {
		try {
			load();
			AdvancedPickaxeEnchantments.LOGGER.info("Loaded configuration from {}", path());
		} catch (IOException | JsonParseException e) {
			AdvancedPickaxeEnchantments.LOGGER.error("Could not load {}, using the previous/default configuration", path(), e);
		}
	}

	public static void save(ApeConfig toSave) throws IOException {
		Path file = path();
		Files.createDirectories(file.getParent());
		try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			GSON.toJson(toSave, writer);
		}
	}
}
