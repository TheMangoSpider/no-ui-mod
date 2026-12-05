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
 * Which machines are on, saved in {@code config/nouimod.json} (all on by default). Every hook
 * checks {@link #on} each time, so switching one off takes effect at once.
 *
 * <p>On a server, the server's switches are the ones that count: they're sent to each player
 * who joins ({@link ConfigSync}), so the player's game draws and clicks the same way.
 */
public final class NoUiConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve(NoUiMod.MOD_ID + ".json");

	/** What's in this game's config file. */
	private static final Map<Machine, Boolean> LOCAL = new EnumMap<>(Machine.class);
	/** What's in effect: this game's own, or a server's while connected to one. */
	private static Map<Machine, Boolean> active = LOCAL;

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

	/** Client: use a server's switches while connected to it, or (null) this game's own again. */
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
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				JsonObject json = GSON.fromJson(reader, JsonObject.class);
				for (Machine machine : Machine.values()) {
					if (json != null && json.has(machine.key)) {
						LOCAL.put(machine, json.get(machine.key).getAsBoolean());
					}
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
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(json, writer);
			}
		} catch (IOException e) {
			NoUiMod.LOGGER.warn("Couldn't save {}", FILE, e);
		}
	}
}
