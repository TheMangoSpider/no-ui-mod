package com.matheus.nouimod.client.render;

import com.matheus.nouimod.client.mixin.EntityRenderDispatcherAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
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
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The glowing, bobbing, spinning hologram of what a station would make (crafting and smithing
 * stations). Armor shows as the 3D model a player or horse wears (with any trim), so you can
 * see what it'll look like on; everything else as its normal dropped item.
 */
public final class ResultHologram {
	/** One texture pixel, in blocks. */
	private static final float PX = 1.0F / 16.0F;
	private static final float ITEM_SCALE = 1.5F;

	/** How the hologram is drawn. */
	public enum Kind {
		NONE,
		/** The normal dropped-item model. */
		ITEM,
		/** Helmet, chestplate, leggings or boots, as worn by a player. */
		ARMOR,
		/** Horse armor, as worn by a horse. */
		HORSE_ARMOR
	}

	/** One frame's snapshot of a hologram. */
	public static final class State {
		public Kind kind = Kind.NONE;
		/** Used when kind is ITEM. */
		public final ItemStackRenderState item = new ItemStackRenderState();
		/** Used for the 3D kinds (ARMOR, HORSE_ARMOR). */
		public @Nullable ResourceKey<EquipmentAsset> asset;
		public EquipmentSlot slot = EquipmentSlot.HEAD;
		public ItemStack stack = ItemStack.EMPTY;
	}

	private final ItemModelResolver itemModelResolver;
	private final EquipmentAssetManager equipmentAssets;
	private final EquipmentLayerRenderer equipmentRenderer;
	// The same models the game uses for player armor and horse armor.
	private final ArmorModelSet<HumanoidModel<HumanoidRenderState>> armorModels;
	private final HorseModel horseArmorModel;
	/** Neutral poses: standing still. */
	private final HumanoidRenderState humanoidPose = new HumanoidRenderState();
	private final EquineRenderState horsePose = new EquineRenderState();

	public ResultHologram(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.equipmentAssets = ((EntityRenderDispatcherAccessor) context.entityRenderer()).nouimod$getEquipmentAssets();
		this.equipmentRenderer = new EquipmentLayerRenderer(this.equipmentAssets, Minecraft.getInstance().getPalettedTextureManager());
		this.armorModels = ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.entityModelSet(), HumanoidModel::new);
		this.horseArmorModel = new HorseModel(context.bakeLayer(ModelLayers.HORSE_ARMOR));
	}

	// ---- Extract ---------------------------------------------------------------------------------

	public void extract(final ItemStack result, final State state, final @Nullable Level level, final int seed) {
		state.item.clear();
		state.asset = null;
		state.stack = ItemStack.EMPTY;
		if (result.isEmpty()) {
			state.kind = Kind.NONE;
			return;
		}
		Equippable equippable = result.get(DataComponents.EQUIPPABLE);
		Kind kind = equippable != null && equippable.assetId().isPresent() ? this.modelKindFor(equippable) : Kind.ITEM;
		state.kind = kind;
		if (kind == Kind.ITEM) {
			this.itemModelResolver.updateForTopItem(state.item, result, ItemDisplayContext.GROUND, level, null, seed);
		} else {
			state.asset = equippable.assetId().get();
			state.slot = equippable.slot();
			state.stack = result;
		}
	}

	/**
	 * Picks a 3D model for equipment, if we have one for it. An item's "equipment asset" lists
	 * which kinds of model it has textures for (worn by a player, on a horse...).
	 * Anything else (elytra, wolf armor, carved pumpkins) keeps its normal dropped look.
	 */
	private Kind modelKindFor(final Equippable equippable) {
		EquipmentClientInfo info = this.equipmentAssets.get(equippable.assetId().get());
		EquipmentSlot slot = equippable.slot();
		boolean humanoidSlot = slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
		if (humanoidSlot && !info.getLayers(humanoidLayerFor(slot)).isEmpty()) {
			return Kind.ARMOR;
		}
		if (!info.getLayers(EquipmentClientInfo.LayerType.HORSE_BODY).isEmpty()) {
			return Kind.HORSE_ARMOR;
		}
		return Kind.ITEM;
	}

	private static EquipmentClientInfo.LayerType humanoidLayerFor(final EquipmentSlot slot) {
		return slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS : EquipmentClientInfo.LayerType.HUMANOID;
	}

	// ---- Submit ----------------------------------------------------------------------------------

	/**
	 * Draws the hologram centred on {@code spot} (relative to the block's corner, as renderers
	 * get the pose). {@code time} is game time in ticks, for the bob and spin.
	 */
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final float time, final Vec3 spot) {
		switch (state.kind) {
			case ITEM -> submitItem(state, poseStack, collector, time, spot);
			case ARMOR -> this.submitArmor(state, poseStack, collector, time, spot);
			case HORSE_ARMOR -> this.submitModel(
				state, poseStack, collector, time, spot, EquipmentClientInfo.LayerType.HORSE_BODY, this.horseArmorModel, this.horsePose, 8.5F, -5.0F, 0.35F
			);
			case NONE -> {
			}
		}
	}

	/** Move to the hologram's spot, with the same bob and spin a dropped item has. */
	private static void applyMotion(final PoseStack poseStack, final float time, final Vec3 spot) {
		float bob = (float) Math.sin(time / 10.0F) * 0.08F;
		poseStack.translate(spot.x, spot.y + bob, spot.z);
		poseStack.rotate(Axis.YP, time / 20.0F);
	}

	private static void submitItem(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final float time, final Vec3 spot) {
		poseStack.pushPose();
		applyMotion(poseStack, time, spot);
		poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
		// Centre the model vertically on the spot, whatever its shape.
		AABB box = state.item.getModelBoundingBox();
		poseStack.translate(0.0F, (float) -(box.minY + box.maxY) / 2.0F, 0.0F);
		// Full brightness so it glows evenly, even in the dark.
		state.item.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** Armor uses a different model per slot, each centred at a different height on the body. */
	private void submitArmor(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final float time, final Vec3 spot) {
		EquipmentSlot slot = state.slot;
		float middleY;
		float scale;
		switch (slot) {
			case HEAD -> { middleY = -4.0F; scale = 0.9F; }
			case CHEST -> { middleY = 6.0F; scale = 0.7F; }
			case LEGS -> { middleY = 16.0F; scale = 0.6F; }
			default -> { middleY = 21.0F; scale = 1.0F; } // FEET
		}
		this.submitModel(state, poseStack, collector, time, spot, humanoidLayerFor(slot), this.armorModels.get(slot), this.humanoidPose, middleY, 0.0F, scale);
	}

	/**
	 * Draws an equipment model as the hologram. Entity models are built around the creature's
	 * body, so {@code middleY}/{@code middleZ} say where the piece's middle is (in model pixels;
	 * y grows downward) so it can be centred on the spot.
	 */
	private <S> void submitModel(
		final State state,
		final PoseStack poseStack,
		final SubmitNodeCollector collector,
		final float time,
		final Vec3 spot,
		final EquipmentClientInfo.LayerType layerType,
		final net.minecraft.client.model.Model<? super S> model,
		final S pose,
		final float middleY,
		final float middleZ,
		final float scale
	) {
		ResourceKey<EquipmentAsset> asset = state.asset;
		if (asset == null) {
			return;
		}
		poseStack.pushPose();
		applyMotion(poseStack, time, spot);
		poseStack.scale(scale, scale, scale);
		poseStack.scale(-1.0F, -1.0F, 1.0F); // entity models are built upside down; vanilla flips them the same way
		poseStack.translate(0.0F, -middleY * PX, -middleZ * PX);
		this.equipmentRenderer.renderLayers(layerType, asset, model, pose, state.stack, poseStack, collector, LightCoordsUtil.FULL_BRIGHT, 0);
		poseStack.popPose();
	}
}
