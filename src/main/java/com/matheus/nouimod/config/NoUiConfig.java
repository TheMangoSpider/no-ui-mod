package com.matheus.nouimod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.matheus.nouimod.NoUiMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Machine switches and local chest, barrel and shulker display sizes, saved in
 * {@code config/nouimod.json}.
 * Switches default to on, and every hook checks {@link #on} each time, so
 * switching one off takes
 * effect at once. Display sizes are client-local and are not synced to servers.
 *
 * <p>
 * On a server, the server's switches are the ones that count: they're sent to
 * each player
 * who joins ({@link ConfigSync}), so the player's game draws and clicks the
 * same way.
 */
public final class NoUiConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(NoUiMod.MOD_ID + ".json");
	private static final double MIN_ITEM_SIZE = 1.0;
	private static final double MAX_ITEM_SIZE = 4.0;
	private static final double DEFAULT_CHEST_ITEM_SIZE = 2.5;
	private static final double DEFAULT_BARREL_ITEM_SIZE = 2.2;
	private static final double DEFAULT_SHULKER_ITEM_SIZE = 2.5;

	/** What's in this game's config file. */
	private static final Map<Machine, Boolean> LOCAL = new EnumMap<>(Machine.class);
	/** What's in effect: this game's own, or a server's while connected to one. */
	private static Map<Machine, Boolean> active = LOCAL;
	private static double chestItemSize = DEFAULT_CHEST_ITEM_SIZE;
	private static double barrelItemSize = DEFAULT_BARREL_ITEM_SIZE;
	private static double shulkerItemSize = DEFAULT_SHULKER_ITEM_SIZE;

	private NoUiConfig() {
	}

	public static boolean on(final Machine machine) {
		return active.getOrDefault(machine, true);
	}

	/** This game's own setting (what the config screen shows and changes). */
	public static boolean local(final Machine machine) {
		return LOCAL.getOrDefault(machine, true);
	}

	public static void setLocal(final Machine machine, final boolean on) {
		LOCAL.put(machine, on);
	}

	public static double chestItemSize() {
		return chestItemSize;
	}

	public static void setChestItemSize(final double size) {
		chestItemSize = clampItemSize(size, DEFAULT_CHEST_ITEM_SIZE);
	}

	public static double barrelItemSize() {
		return barrelItemSize;
	}

	public static void setBarrelItemSize(final double size) {
		barrelItemSize = clampItemSize(size, DEFAULT_BARREL_ITEM_SIZE);
	}

	public static double shulkerItemSize() {
		return shulkerItemSize;
	}

	public static void setShulkerItemSize(final double size) {
		shulkerItemSize = clampItemSize(size, DEFAULT_SHULKER_ITEM_SIZE);
	}

	/**
	 * Client: use a server's switches while connected to it, or (null) this game's
	 * own again.
	 */
	public static void useServer(final Map<Machine, Boolean> server) {
		active = server == null ? LOCAL : new EnumMap<>(server);
	}

	/** The switches in effect, to send to a player who joins. */
	public static Map<Machine, Boolean> activeCopy() {
		Map<Machine, Boolean> copy = new EnumMap<>(Machine.class);
		for (Machine machine : Machine.values()) {
			copy.put(machine, on(machine));
		}
		return copy;
	}

	public static void load() {
		for (Machine machine : Machine.values()) {
			LOCAL.put(machine, true);
		}
		chestItemSize = DEFAULT_CHEST_ITEM_SIZE;
		barrelItemSize = DEFAULT_BARREL_ITEM_SIZE;
		shulkerItemSize = DEFAULT_SHULKER_ITEM_SIZE;
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				JsonObject json = GSON.fromJson(reader, JsonObject.class);
				for (Machine machine : Machine.values()) {
					if (json != null && json.has(machine.key)) {
						LOCAL.put(machine, json.get(machine.key).getAsBoolean());
					}
				}
				if (json != null && json.has("chest_item_size")) {
					chestItemSize = clampItemSize(json.get("chest_item_size").getAsDouble(), DEFAULT_CHEST_ITEM_SIZE);
				}
				if (json != null && json.has("barrel_item_size")) {
					barrelItemSize = clampItemSize(json.get("barrel_item_size").getAsDouble(), DEFAULT_BARREL_ITEM_SIZE);
				}
				if (json != null && json.has("shulker_item_size")) {
					shulkerItemSize = clampItemSize(json.get("shulker_item_size").getAsDouble(), DEFAULT_SHULKER_ITEM_SIZE);
				}
			} catch (IOException | RuntimeException e) {
				NoUiMod.LOGGER.warn("Couldn't read {}, using defaults", FILE, e);
			}
		}
		save(); // writes any switches missing from the file, so they're easy to find
	}

	public static void save() {
		JsonObject json = new JsonObject();
		for (Machine machine : Machine.values()) {
			json.addProperty(machine.key, local(machine));
		}
		json.addProperty("chest_item_size", chestItemSize);
		json.addProperty("barrel_item_size", barrelItemSize);
		json.addProperty("shulker_item_size", shulkerItemSize);
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(json, writer);
			}
		} catch (IOException e) {
			NoUiMod.LOGGER.warn("Couldn't save {}", FILE, e);
		}
	}

	private static double clampItemSize(final double size, final double fallback) {
		return Double.isFinite(size) ? Math.max(MIN_ITEM_SIZE, Math.min(MAX_ITEM_SIZE, size)) : fallback;
	}
}
