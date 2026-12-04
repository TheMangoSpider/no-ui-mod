package com.matheus.nouimod.client.render;

import com.matheus.nouimod.block.CraftingStationBlock;
import com.matheus.nouimod.block.entity.CraftingStationBlockEntity;
import com.matheus.nouimod.client.mixin.EntityRenderDispatcherAccessor;
import com.matheus.nouimod.client.render.CraftingStationRenderState.PreviewKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws a crafting station's contents: the 9 grid items lying flat in the cells of the
 * table's texture, a highlight on the cell being looked at, and the result floating above
 * as a glowing, bobbing, spinning hologram.
 */
public class CraftingStationRenderer implements BlockEntityRenderer<CraftingStationBlockEntity, CraftingStationRenderState> {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	private static final float CELL_ITEM_SCALE = 0.17F;
	private static final float HOLOGRAM_ITEM_SCALE = 1.5F;
	/** White, about 30% opaque. */
	private static final int HIGHLIGHT_COLOR = 0x50FFFFFF;

	private final ItemModelResolver itemModelResolver;
	private final Font font;
	private final EquipmentAssetManager equipmentAssets;
	private final EquipmentLayerRenderer equipmentRenderer;

	// The same models the game uses for player armor and horse armor.
	private final ArmorModelSet<HumanoidModel<HumanoidRenderState>> armorModels;
	private final HorseModel horseArmorModel;
	/** Neutral poses: standing still. */
	private final HumanoidRenderState humanoidPose = new HumanoidRenderState();
	private final EquineRenderState horsePose = new EquineRenderState();

	public CraftingStationRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
		this.equipmentAssets = ((EntityRenderDispatcherAccessor) context.entityRenderer()).nouimod$getEquipmentAssets();
		this.equipmentRenderer = new EquipmentLayerRenderer(this.equipmentAssets, Minecraft.getInstance().getPalettedTextureManager());
		this.armorModels = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.entityModelSet(), HumanoidModel::new);
		this.horseArmorModel = new HorseModel(context.bakeLayer(ModelLayers.HORSE_ARMOR));
	}

	@Override
	public CraftingStationRenderState createRenderState() {
		return new CraftingStationRenderState();
	}

	// ---- Extract: copy what we need out of the block entity -----------------------------------

	@Override
	public void extractRenderState(
		final CraftingStationBlockEntity station,
		final CraftingStationRenderState state,
		final float partialTicks,
		final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(station, state, partialTicks, cameraPosition, breakProgress);
		Level level = station.getLevel();
		BlockPos pos = station.getBlockPos();
		state.facing = station.getBlockState().getValue(CraftingStationBlock.FACING);
		state.time = level != null ? level.getGameTime() + partialTicks : 0;
		// The block is solid, so the light *inside* it is zero, which made the items render black.
		// Use the light of the air just above the table, where the items actually sit.
		if (level != null) {
			state.lightCoords = LightCoordsUtil.getLightCoords(level, pos.above());
		}

		int seed = (int) pos.asLong();
		while (state.cells.size() < CraftingStationBlockEntity.SIZE * CraftingStationBlockEntity.SIZE) {
			state.cells.add(new ItemStackRenderState());
		}
		for (int slot = 0; slot < state.cells.size(); slot++) {
			ItemStack stack = station.getItem(slot);
			this.itemModelResolver.updateForTopItem(state.cells.get(slot), stack, ItemDisplayContext.FIXED, level, null, seed + slot);
			state.counts[slot] = stack.getCount();
		}

		// Which cell is the crosshair on? Only the local player's view matters here.
		HitResult hit = Minecraft.getInstance().hitResult;
		state.hoveredCell = hit instanceof BlockHitResult blockHit
				&& blockHit.getType() == HitResult.Type.BLOCK
				&& blockHit.getBlockPos().equals(pos)
				&& blockHit.getDirection() == Direction.UP
			? CraftingStationBlock.cellAt(station.getBlockState(), pos, blockHit)
			: -1;

		this.extractPreview(station.getPreview(), state, level, seed);
	}

	private void extractPreview(final ItemStack preview, final CraftingStationRenderState state, final @Nullable Level level, final int seed) {
		state.previewItem.clear();
		state.previewAsset = null;
		state.previewStack = ItemStack.EMPTY;
		if (preview.isEmpty()) {
			state.previewKind = PreviewKind.NONE;
			return;
		}

		Equippable equippable = preview.get(DataComponents.EQUIPPABLE);
		PreviewKind kind = equippable != null && equippable.assetId().isPresent() ? this.modelKindFor(equippable) : PreviewKind.ITEM;
		state.previewKind = kind;
		if (kind == PreviewKind.ITEM) {
			this.itemModelResolver.updateForTopItem(state.previewItem, preview, ItemDisplayContext.GROUND, level, null, seed);
		} else {
			state.previewAsset = equippable.assetId().get();
			state.previewSlot = equippable.slot();
			state.previewStack = preview;
		}
	}

	/**
	 * Picks a 3D model for equipment, if we have one for it. An item's "equipment asset" lists
	 * which kinds of model it has textures for (worn by a player, on a horse...).
	 * Anything else (elytra, wolf armor, carved pumpkins) keeps its normal dropped look.
	 */
	private PreviewKind modelKindFor(final Equippable equippable) {
		EquipmentClientInfo info = this.equipmentAssets.get(equippable.assetId().get());
		EquipmentSlot slot = equippable.slot();
		boolean humanoidSlot = slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
		if (humanoidSlot && !info.getLayers(humanoidLayerFor(slot)).isEmpty()) {
			return PreviewKind.ARMOR;
		}
		if (!info.getLayers(EquipmentClientInfo.LayerType.HORSE_BODY).isEmpty()) {
			return PreviewKind.HORSE_ARMOR;
		}
		return PreviewKind.ITEM;
	}

	private static EquipmentClientInfo.LayerType humanoidLayerFor(final EquipmentSlot slot) {
		return slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
	}

	// ---- Submit: draw it ----------------------------------------------------------------------

	@Override
	public void submit(
		final CraftingStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera
	) {
		this.submitGrid(state, poseStack, collector);
		if (state.hoveredCell >= 0) {
			submitHighlight(state, poseStack, collector);
		}

		switch (state.previewKind) {
			case ITEM -> this.submitItemHologram(state, poseStack, collector);
			case ARMOR -> this.submitArmorHologram(state, poseStack, collector);
			case HORSE_ARMOR -> this.submitModelHologram(
				state, poseStack, collector, EquipmentClientInfo.LayerType.HORSE_BODY, this.horseArmorModel, this.horsePose, 8.5F, -5.0F, 0.35F
			);
			case NONE -> {
			}
		}
	}

	/** Centre of a cell on the top face, in block coordinates (0-1). Index 0 = x, 1 = z. */
	private static float[] cellCentre(final Direction facing, final int slot) {
		Direction toward = facing;
		Direction right = facing.getOpposite().getClockWise();
		float down = (slot / 3 - 1) * CraftingStationBlock.CELL_PIXELS * PX;
		float across = (slot % 3 - 1) * CraftingStationBlock.CELL_PIXELS * PX;
		return new float[] {
			0.5F + down * toward.getStepX() + across * right.getStepX(),
			0.5F + down * toward.getStepZ() + across * right.getStepZ()
		};
	}

	/** The 9 items, lying flat in the texture's cells, "upright" for the player who placed the table. */
	private void submitGrid(final CraftingStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		Direction back = state.facing.getOpposite();
		for (int slot = 0; slot < state.cells.size(); slot++) {
			ItemStackRenderState item = state.cells.get(slot);
			if (item.isEmpty()) {
				continue;
			}
			float[] centre = cellCentre(state.facing, slot);
			poseStack.pushPose();
			poseStack.translate(centre[0], 1.0F + PX / 4.0F, centre[1]);
			poseStack.rotateDegrees(Axis.YP, 180.0F - back.toYRot()); // top of the sprite points away from the player
			poseStack.rotateDegrees(Axis.XP, -90.0F);                  // lay it flat, face up
			poseStack.pushPose();
			poseStack.scale(CELL_ITEM_SCALE, CELL_ITEM_SCALE, CELL_ITEM_SCALE);
			item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();

			if (state.counts[slot] > 1) {
				ItemCountText.submit(poseStack, collector, this.font, item, state.counts[slot], CELL_ITEM_SCALE, state.lightCoords);
			}
			poseStack.popPose();
		}
	}

	/** A see-through white square over the cell the player is looking at. */
	private static void submitHighlight(final CraftingStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		float[] centre = cellCentre(state.facing, state.hoveredCell);
		float half = CraftingStationBlock.CELL_PIXELS * PX / 2.0F;
		float x0 = centre[0] - half;
		float x1 = centre[0] + half;
		float z0 = centre[1] - half;
		float z1 = centre[1] + half;
		float y = 1.0F + PX / 8.0F; // just above the surface so it doesn't flicker into it
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			buffer.addVertex(pose, x0, y, z0).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x0, y, z1).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x1, y, z1).setColor(HIGHLIGHT_COLOR);
			buffer.addVertex(pose, x1, y, z0).setColor(HIGHLIGHT_COLOR);
		});
	}

	/** Move to the hologram's spot, with the same bob and spin a dropped item has. */
	private static void applyHologramMotion(final CraftingStationRenderState state, final PoseStack poseStack) {
		float bob = (float) Math.sin(state.time / 10.0F) * 0.08F;
		poseStack.translate(0.5F, (float) CraftingStationBlockEntity.HOLOGRAM_Y + bob, 0.5F);
		poseStack.rotate(Axis.YP, state.time / 20.0F);
	}

	private void submitItemHologram(final CraftingStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		poseStack.pushPose();
		applyHologramMotion(state, poseStack);
		poseStack.scale(HOLOGRAM_ITEM_SCALE, HOLOGRAM_ITEM_SCALE, HOLOGRAM_ITEM_SCALE);
		// Centre the model vertically on the hologram spot, whatever its shape.
		AABB box = state.previewItem.getModelBoundingBox();
		poseStack.translate(0.0F, (float) -(box.minY + box.maxY) / 2.0F, 0.0F);
		// Full brightness so it glows evenly, even in the dark.
		state.previewItem.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** Armor uses a different model per slot, each centred at a different height on the body. */
	private void submitArmorHologram(final CraftingStationRenderState state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		EquipmentSlot slot = state.previewSlot;
		float middleY;
		float scale;
		switch (slot) {
			case HEAD -> { middleY = -4.0F; scale = 0.9F; }
			case CHEST -> { middleY = 6.0F; scale = 0.7F; }
			case LEGS -> { middleY = 16.0F; scale = 0.6F; }
			default -> { middleY = 21.0F; scale = 1.0F; } // FEET
		}
		this.submitModelHologram(state, poseStack, collector, humanoidLayerFor(slot), this.armorModels.get(slot), this.humanoidPose, middleY, 0.0F, scale);
	}

	/**
	 * Draws an equipment model as the hologram. Entity models are
	 * built around the creature's body, so {@code middleY}/{@code middleZ} say where the piece's
	 * middle is (in model pixels; y grows downward) so it can be centred on the hologram spot.
	 */
	private <S> void submitModelHologram(
		final CraftingStationRenderState state,
		final PoseStack poseStack,
		final SubmitNodeCollector collector,
		final EquipmentClientInfo.LayerType layerType,
		final net.minecraft.client.model.Model<? super S> model,
		final S pose,
		final float middleY,
		final float middleZ,
		final float scale
	) {
		ResourceKey<EquipmentAsset> asset = state.previewAsset;
		if (asset == null) {
			return;
		}
		poseStack.pushPose();
		applyHologramMotion(state, poseStack);
		poseStack.scale(scale, scale, scale);
		poseStack.scale(-1.0F, -1.0F, 1.0F); // entity models are built upside down; vanilla flips them the same way
		poseStack.translate(0.0F, -middleY * PX, -middleZ * PX);
		this.equipmentRenderer.renderLayers(
			layerType, asset, model, pose, state.previewStack, poseStack, collector, LightCoordsUtil.FULL_BRIGHT, 0
		);
		poseStack.popPose();
	}
}
