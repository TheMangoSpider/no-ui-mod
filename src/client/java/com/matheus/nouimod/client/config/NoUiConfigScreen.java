package com.matheus.nouimod.client.config;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

/**
 * The mod's settings: an on/off switch for every machine, grouped like the mod (storage,
 * workstations, shortcuts). Built from vanilla's own options screen. Opened from Mod Menu.
 *
 * <p>Changes are saved to {@code config/nouimod.json}. On a server, its config controls machine
 * switches; chest, barrel and shulker item sizes remain local visual preferences.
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
			if (group == Machine.Group.STORAGE) {
				switches.add(itemSizeOption("chest_item_size", NoUiConfig.chestItemSize(), NoUiConfig::setChestItemSize));
				switches.add(itemSizeOption("barrel_item_size", NoUiConfig.barrelItemSize(), NoUiConfig::setBarrelItemSize));
				switches.add(itemSizeOption("shulker_item_size", NoUiConfig.shulkerItemSize(), NoUiConfig::setShulkerItemSize));
			}
			this.list.addSmall(switches.toArray(new OptionInstance<?>[0]));
		}
	}

	private static OptionInstance<Integer> itemSizeOption(
		final String key, final double size, final java.util.function.DoubleConsumer setter
	) {
		return new OptionInstance<>(
			"config.nouimod." + key,
			OptionInstance.noTooltip(),
			(caption, value) -> Component.translatable(
				"options.generic_value", caption, Component.literal(String.format(Locale.ROOT, "%.1f px", value / 10.0))
			),
			new OptionInstance.IntRange(10, 40),
			(int) Math.round(size * 10.0),
			value -> setter.accept(value / 10.0)
		);
	}

	@Override
	public void removed() {
		super.removed();
		NoUiConfig.save();
	}
}
