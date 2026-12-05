package com.matheus.nouimod.client.vehicle;

import com.matheus.nouimod.chest.ChestLayout;
import com.matheus.nouimod.chest.NoUiVehicleChest;
import com.matheus.nouimod.client.HoveredItem;
import com.matheus.nouimod.client.render.StandingItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestBoat;
import net.minecraft.world.entity.vehicle.boat.ChestRaft;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The open chest on a chest boat or chest minecart, part of the boat's or cart's per-frame
 * snapshot. While the lid is open (or swinging), vanilla's fixed chest is hidden and this draws
 * a real chest in its place, lid swinging, turned to face whoever opened it, with the items
 * standing inside exactly like in a placed chest ({@link StandingItems}).
 *
 * <p>The chest is drawn as a chest block, in a "block space" the boat's or cart's renderer sets
 * up where the chest sits. Which item the player is aiming at is worked out right there, from
 * where the chest really is on screen, so it's right even while the boat or cart moves.
 */
public final class VehicleChestDrawing {
	/** Chest boats' and minecarts' renderers each make one of these, with the chest model. */
	public record Resources(ChestModel model, SpriteId sprite, SpriteGetter sprites, Font font) {
		public static Resources create(final EntityRendererProvider.Context context) {
			return new Resources(
				new ChestModel(context.bakeLayer(ChestRenderer.LAYERS.single())),
				Sheets.chooseSprite(ChestRenderState.ChestMaterialType.REGULAR, ChestType.SINGLE),
				context.getSprites(),
				context.getFont()
			);
		}
	}

	/** Whether the chest is drawn by us (lid at least partly open). */
	public boolean show;
	private float openness;
	/** Open for real (not just swinging shut): only then can items be aimed at. */
	private boolean clickedOpen;
	private Direction facing = Direction.SOUTH;
	/** A minecart's facing is in the world; a boat's in the boat's own terms. */
	private boolean worldFacing;
	private int entityId;
	/** For a boat: how far down (in the boat model's space) the chest stands. Rafts' chests sit higher. */
	private float boatChestFloor;
	private @Nullable Container items;
	private final StandingItems standing = new StandingItems();

	public void extract(final Entity entity, final float partialTicks) {
		this.show = false;
		this.items = null;
		boolean ours = entity instanceof ChestBoat || entity instanceof ChestRaft || entity instanceof MinecartChest;
		if (!ours || !(entity instanceof NoUiVehicleChest chest) || !(entity instanceof Container contents)) {
			return;
		}
		this.openness = chest.nouimod$lidOpenness(partialTicks);
		if (this.openness <= 0.0F) {
			return;
		}
		this.show = true;
		this.clickedOpen = chest.nouimod$isLidOpen();
		this.facing = chest.nouimod$chestFacing();
		this.worldFacing = !(entity instanceof AbstractChestBoat);
		this.entityId = entity.getId();
		this.boatChestFloor = (entity instanceof ChestRaft ? -2.1F : 3.0F) / 16.0F;
		this.items = contents;
		this.standing.extractFor(entity.level(), contents, ChestLayout.chestFrame(this.facing), entity.getId() * 31, Minecraft.getInstance().getItemModelResolver());
	}

	public float boatChestFloor() {
		return this.boatChestFloor;
	}

	/**
	 * Draws the chest and its items. The pose must be at the corner of the chest's block space
	 * (a unit cube where the chest sits, as a placed chest would in its block).
	 */
	public void submit(final PoseStack poseStack, final SubmitNodeCollector collector, final int lightCoords, final Resources resources) {
		Direction local = this.facing;
		if (this.worldFacing) {
			// Turn the world direction into the cart's block space (the cart may be turned any way).
			Matrix3f toLocal = new Matrix3f(poseStack.last().normal()).transpose();
			Vector3f along = toLocal.transform(new Vector3f(this.facing.getStepX(), 0.0F, this.facing.getStepZ()));
			local = Direction.getApproximateNearest(along.x, 0.0F, along.z);
		}
		ChestLayout.Frame frame = ChestLayout.chestFrame(local);
		this.standing.reframe(frame);
		this.standing.setHoveredSlot(this.aim(poseStack, frame));

		// The chest, lid swinging like a placed chest's.
		poseStack.pushPose();
		poseStack.mulPose(ChestRenderer.modelTransformation(local));
		float closed = 1.0F - this.openness;
		float eased = 1.0F - closed * closed * closed;
		collector.submitModel(resources.model(), eased, poseStack, lightCoords, OverlayTexture.NO_OVERLAY, -1, resources.sprite(), resources.sprites(), 0);
		poseStack.popPose();

		this.standing.submit(poseStack, collector, resources.font(), lightCoords);
	}

	/** Works out (and records, for a click) which item the player is aiming at; returns it, or -1. */
	private int aim(final PoseStack poseStack, final ChestLayout.Frame frame) {
		Minecraft minecraft = Minecraft.getInstance();
		boolean targeted = minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.entityId;
		if (!this.clickedOpen || !targeted || minecraft.player == null || this.items == null) {
			VehicleChestAim.clear(this.entityId);
			HoveredItem.clear(this.entityId);
			return -1;
		}
		float partialTicks = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		// The pose maps block space to the world, relative to the camera.
		Vec3 camera = minecraft.gameRenderer.mainCamera().position();
		Vec3 eyeWorld = minecraft.player.getEyePosition(partialTicks).subtract(camera);
		Vec3 lookWorld = minecraft.player.getViewVector(partialTicks);
		Matrix4f toLocal = new Matrix4f(poseStack.last().pose()).invert();
		Vector3f eye = toLocal.transformPosition(new Vector3f((float) eyeWorld.x, (float) eyeWorld.y, (float) eyeWorld.z));
		Vector3f look = toLocal.transformDirection(new Vector3f((float) lookWorld.x, (float) lookWorld.y, (float) lookWorld.z));
		Vec3 eyeLocal = new Vec3(eye.x, eye.y, eye.z);
		Vec3 lookLocal = new Vec3(look.x, look.y, look.z);
		// Distances along the look come out in blocks, since the look wasn't normalised.
		double reach = minecraft.player.entityInteractionRange() + 1.0;
		double[] hit = ChestLayout.slotHit(frame, BlockPos.ZERO, this.items, eyeLocal, lookLocal, reach);
		int slot = hit != null ? (int) hit[0] : -1;
		boolean inside = hit != null || ChestLayout.looksInto(frame, BlockPos.ZERO, eyeLocal, eyeLocal.add(lookLocal.scale(reach)));
		VehicleChestAim.set(this.entityId, slot, inside);
		if (inside) {
			HoveredItem.set(this.entityId, slot); // -1 between items: still in it
		} else {
			HoveredItem.clear(this.entityId);
		}
		return slot;
	}
}
