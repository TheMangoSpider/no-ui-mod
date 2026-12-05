package com.matheus.nouimod.client.anvil;

import com.matheus.nouimod.anvil.AnvilInteractions;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AnvilMenu;

/**
 * Typing a new name on an anvil's readout, like editing a sign. It's a "screen" only so the
 * keyboard comes here: it draws nothing (no menu, no blur, the game keeps running), and the text
 * shows up live on the anvil's name line instead. Enter sets the name, Esc cancels.
 */
public class AnvilRenameScreen extends Screen {
	private final BlockPos pos;
	private final String startName;
	private EditBox box;

	public AnvilRenameScreen(final BlockPos pos, final String startName) {
		super(Component.translatable("container.repair"));
		this.pos = pos;
		this.startName = startName;
	}

	public BlockPos pos() {
		return this.pos;
	}

	/** What's typed so far. */
	public String value() {
		return this.box != null ? this.box.getValue() : this.startName;
	}

	/** Where the text cursor is, in characters. */
	public int cursor() {
		return this.box != null ? this.box.getCursorPosition() : this.startName.length();
	}

	@Override
	protected void init() {
		// An invisible text box does the typing (cursor, deleting, pasting...); we never draw it.
		this.box = new EditBox(this.font, 0, 0, 200, 20, Component.empty());
		this.box.setMaxLength(AnvilMenu.MAX_NAME_LENGTH);
		this.box.setValue(this.startName);
		this.box.setCanLoseFocus(false);
		this.addWidget(this.box);
		this.setInitialFocus(this.box);
		AnvilReadout.editing = this;
	}

	@Override
	public boolean keyPressed(final KeyEvent event) {
		if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
			ClientPlayNetworking.send(new AnvilInteractions.Rename(this.pos, this.box.getValue()));
			this.onClose();
			return true;
		}
		return super.keyPressed(event); // Esc closes without renaming; everything else goes to the text box
	}

	@Override
	public void removed() {
		if (AnvilReadout.editing == this) {
			AnvilReadout.editing = null;
		}
	}

	/** Draws nothing: the name shows on the anvil itself. */
	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick) {
	}

	/** No darkening or blur: the world stays in view. */
	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick) {
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
