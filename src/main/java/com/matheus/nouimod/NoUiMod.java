package com.matheus.nouimod;

import com.matheus.nouimod.chest.EnderChestSync;
import com.matheus.nouimod.chest.SlotTakes;
import com.matheus.nouimod.chest.VehicleChests;
import com.matheus.nouimod.registry.JobSites;
import com.matheus.nouimod.registry.ModBlocks;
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

		ModBlocks.init();
		JobSites.init();
		EnderChestSync.init();
		VehicleChests.init();
		SlotTakes.init();

		LOGGER.info("No-UI Mod loaded!");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
