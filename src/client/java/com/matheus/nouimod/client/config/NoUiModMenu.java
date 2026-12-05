package com.matheus.nouimod.client.config;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Adds the mod's settings button to Mod Menu's mod list (only loaded if Mod Menu is installed). */
public class NoUiModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return NoUiConfigScreen::new;
	}
}
