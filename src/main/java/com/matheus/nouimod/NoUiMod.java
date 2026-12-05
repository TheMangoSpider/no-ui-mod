package com.matheus.nouimod;

import com.matheus.nouimod.config.ConfigSync;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.chest.EnderChestSync;
import com.matheus.nouimod.chest.SlotTakes;
import com.matheus.nouimod.chest.VehicleChests;
import com.matheus.nouimod.anvil.AnvilInteractions;
import com.matheus.nouimod.beacon.BeaconInteractions;
import com.matheus.nouimod.brewing.BrewingInteractions;
import com.matheus.nouimod.loom.LoomInteractions;
import com.matheus.nouimod.enchanting.EnchantingInteractions;
import com.matheus.nouimod.registry.JobSites;
import com.matheus.nouimod.registry.ModBlocks;
import com.matheus.nouimod.stonecutter.StonecutterInteractions;
import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NoUiMod implements ModInitializer {
	public static final String MOD_ID = "nouimod";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// This code runs as soon as Minecraft is in a mod-load-ready state.
		// However, some things (like resources) may still be uninitialized.
		// Proceed with mild caution.

		// Which machines are switched on (config/nouimod.json), and sending the server's to players.
		NoUiConfig.load();
		ConfigSync.init();
		ModBlocks.init();
		JobSites.init();
		EnderChestSync.init();
		VehicleChests.init();
		SlotTakes.init();
		AnvilInteractions.init();
		StonecutterInteractions.init();
		EnchantingInteractions.init();
		BeaconInteractions.init();
		BrewingInteractions.init();
		LoomInteractions.init();

		LOGGER.info("No-UI Mod loaded!");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
