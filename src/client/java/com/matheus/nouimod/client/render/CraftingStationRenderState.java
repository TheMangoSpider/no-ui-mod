package com.matheus.nouimod.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import org.jspecify.annotations.Nullable;

/**
 * A snapshot of what to draw for one crafting station this frame.
 * Minecraft fills it from the block entity ("extract"), then draws from it ("submit").
 */
public class CraftingStationRenderState extends BlockEntityRenderState {
	/** How the result hologram is drawn. */
	public enum PreviewKind {
		NONE,
		/** The normal dropped-item model. */
		ITEM,
		/** Helmet, chestplate, leggings or boots, as worn by a player. */
		ARMOR,
		/** Horse armor, as worn by a horse. */
		HORSE_ARMOR
	}

	public Direction facing = Direction.NORTH;
	/** The 9 grid cells, row by row. */
	public final List<ItemStackRenderState> cells = new ArrayList<>();
	/** How many items are in each cell; the number is shown when it's more than 1. */
	public final int[] counts = new int[9];
	/** The cell the player is looking at (0-8), or -1. */
	public int hoveredCell = -1;
	/** Game time in ticks, including the fraction of the current tick, for the bob and spin. */
	public float time;

	public PreviewKind previewKind = PreviewKind.NONE;
	/** Used when previewKind is ITEM. */
	public final ItemStackRenderState previewItem = new ItemStackRenderState();
	/** Used for the 3D kinds (ARMOR, HORSE_ARMOR). */
	public @Nullable ResourceKey<EquipmentAsset> previewAsset;
	public EquipmentSlot previewSlot = EquipmentSlot.HEAD;
	public ItemStack previewStack = ItemStack.EMPTY;
}
