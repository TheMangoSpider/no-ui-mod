package com.matheus.nouimod.client.config;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

/**
 * The mod's settings: an on/off switch for every machine, grouped like the mod (storage,
 * workstations, shortcuts). Built from vanilla's own options screen. Opened from Mod Menu.
 *
 * <p>Changes are saved to {@code config/nouimod.json} and take effect at once in singleplayer.
 * On a server, the server's own config decides; this only changes your singleplayer worlds.
 */
public class NoUiConfigScreen extends OptionsSubScreen {
	public NoUiConfigScreen(final Screen parent) {
		super(parent, Minecraft.getInstance().options, Component.translatable("config.nouimod.title"));
	}

	@Override
	protected void addOptions() {
		if (this.list == null) {
			return;
		}
		for (Machine.Group group : Machine.Group.values()) {
			this.list.addHeader(Component.translatable("config.nouimod.group." + group.name().toLowerCase()));
			List<OptionInstance<?>> switches = new ArrayList<>();
			for (Machine machine : Machine.values()) {
				if (machine.group == group) {
					switches.add(OptionInstance.createBoolean(
						"config.nouimod." + machine.key,
						OptionInstance.cachedConstantTooltip(Component.translatable("config.nouimod." + machine.key + ".tooltip")),
						NoUiConfig.local(machine),
						on -> NoUiConfig.setLocal(machine, on)
					));
				}
			}
			this.list.addSmall(switches.toArray(new OptionInstance<?>[0]));
		}
	}

	@Override
	public void removed() {
		super.removed();
		NoUiConfig.save();
	}
}
