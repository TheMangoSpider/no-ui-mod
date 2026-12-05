package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.brewing.BrewingLayout;
import com.matheus.nouimod.brewing.NoUiBrewing;
import com.matheus.nouimod.client.brewing.BrewingAim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Brewing stands (vanilla draws the stand and its bottles; this adds):
 * <ul>
 *   <li>the fuel, on the yellow rod in the middle: lit up from the bottom as far as there's fuel
 *       left, greyed out above that;</li>
 *   <li>stored blaze powder, leaning against the rod with its count;</li>
 *   <li>the ingredient, small, floating and turning above the rod; while it brews it dissolves,
 *       shrinking away (and spinning faster), then it's back at full size for the next brew;</li>
 *   <li>the name of the bottle or ingredient you're aiming at.</li>
 * </ul>
 */
public class BrewingStandRenderer implements BlockEntityRenderer<BrewingStandBlockEntity, BrewingStandRenderer.State> {
	private static final float PX = 1.0F / 16.0F;
	private static final RenderType BLOCK_ATLAS = RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);
	private static final SpriteId STAND = new SpriteId(TextureAtlas.LOCATION_BLOCKS, Identifier.withDefaultNamespace("block/brewing_stand"));
	/** The rod's visible part, above the base: 2 to 14 pixels. */
	private static final float ROD_BOTTOM = 2.0F;
	private static final float ROD_TOP = 14.0F;
	/** The empty part of the rod: its own texture, greyed. */
	private static final int DRAINED = 0xFF555555;
	private static final float POWDER_SIZE = 0.22F;
	private static final float HOVERED_GROWTH = 1.25F;
	private static final float TEXT_SCALE = 0.012F;

	public static class State extends BlockEntityRenderState {
		/** False when the brewing stand is switched off in the config: vanilla's, nothing added. */
		public boolean on;
		public float fuelLeft;
		/** How far the ingredient has dissolved, 0 to 1 (eased). */
		public float dissolve;
		/** -1 when not brewing. */
		public float brewProgress;
		public float time;
		/** Which way the viewer is, around the stand (radians), for things that face them. */
		public float towardViewer;
		public final ItemStackRenderState ingredient = new ItemStackRenderState();
		public int ingredientCount;
		public final ItemStackRenderState powder = new ItemStackRenderState();
		public int powderCount;
		/** -1, a bottle (0-2) or the ingredient (3). */
		public int hovered = -1;
		public @Nullable Component label;
		public Vec3 labelAt = Vec3.ZERO;
	}

	private final ItemModelResolver itemModelResolver;
	private final SpriteGetter sprites;
	private final Font font;

	public BrewingStandRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.sprites = context.sprites();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final BrewingStandBlockEntity stand, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(stand, state, partialTicks, cameraPosition, breakProgress);
		NoUiBrewing brewing = (NoUiBrewing) stand;
		Level level = stand.getLevel();
		BlockPos pos = stand.getBlockPos();
		state.on = NoUiConfig.on(Machine.BREWING_STAND);
		if (!state.on) {
			BrewingAim.clear(pos);
			return;
		}
		int seed = (int) pos.asLong();
		state.fuelLeft = brewing.nouimod$fuelLeft();
		state.brewProgress = brewing.nouimod$brewProgress(partialTicks);
		state.time = level != null ? level.getGameTime() + partialTicks : 0.0F;
		// Starts dissolving visibly the moment brewing starts, is nearly gone at the end, then grows back.
		float target = state.brewProgress < 0.0F ? 0.0F : BrewingLayout.BREW_START + (1.0F - BrewingLayout.BREW_START) * state.brewProgress;
		state.dissolve = brewing.nouimod$easeDissolve(target, state.time);
		state.towardViewer = (float) Math.atan2(cameraPosition.x - (pos.getX() + 0.5), cameraPosition.z - (pos.getZ() + 0.5));
		ItemStack ingredient = stand.getItem(BrewingLayout.INGREDIENT);
		ItemStack powder = stand.getItem(BrewingLayout.FUEL);
		this.itemModelResolver.updateForTopItem(state.ingredient, ingredient, ItemDisplayContext.FIXED, level, null, seed);
		this.itemModelResolver.updateForTopItem(state.powder, powder, ItemDisplayContext.FIXED, level, null, seed + 1);
		state.ingredientCount = ingredient.getCount();
		state.powderCount = powder.getCount();

		state.hovered = -1;
		state.label = null;
		BrewingAim.Aim aim = this.aim(stand, pos, partialTicks);
		if (aim == null) {
			BrewingAim.clear(pos);
			return;
		}
		BrewingAim.set(aim);
		state.hovered = aim.target();
		if (aim.target() >= 0) {
			ItemStack stack = stand.getItem(aim.target());
			if (aim.target() == BrewingLayout.INGREDIENT) {
				state.label = stack.getHoverName().copy().append(" ×" + stack.getCount());
				state.labelAt = new Vec3(0.5, this.ingredientHeight(state) + BrewingLayout.INGREDIENT_SIZE * 0.75, 0.5);
			} else {
				state.label = stack.getHoverName();
				state.labelAt = BrewingLayout.bottleCentre(aim.target()).add(0.0, 0.42, 0.0);
			}
		}
	}

	/**
	 * What the player is aiming at, or null if not the stand at all: the nearest filled bottle or
	 * the ingredient the line of sight passes through, otherwise the stand itself (-1).
	 */
	private BrewingAim.@Nullable Aim aim(final BrewingStandBlockEntity stand, final BlockPos pos, final float partialTicks) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return null;
		}
		Vec3 corner = Vec3.atLowerCornerOf(pos);
		Vec3 eye = player.getEyePosition(partialTicks).subtract(corner);
		double reach = player.blockInteractionRange() + 1.0;
		Vec3 end = eye.add(player.getViewVector(partialTicks).scale(reach));
		int target = -1;
		double best = Double.MAX_VALUE;
		for (int slot = 0; slot <= BrewingLayout.INGREDIENT; slot++) {
			if (stand.getItem(slot).isEmpty()) {
				continue;
			}
			AABB box = slot == BrewingLayout.INGREDIENT ? BrewingLayout.ingredientBox() : BrewingLayout.bottleBox(slot);
			Optional<Vec3> hit = box.contains(eye) ? Optional.of(eye) : box.clip(eye, end);
			if (hit.isPresent() && hit.get().distanceTo(eye) < best) {
				best = hit.get().distanceTo(eye);
				target = slot;
			}
		}
		if (target < 0) {
			Optional<Vec3> hit = BrewingLayout.standBox().clip(eye, end);
			if (hit.isEmpty()) {
				return null;
			}
			best = hit.get().distanceTo(eye);
		}
		// Something else in front (another block, a mob) gets the click instead.
		HitResult hit = minecraft.hitResult;
		boolean thisBlock = hit instanceof BlockHitResult blockHit && blockHit.getBlockPos().equals(pos);
		if (hit != null && hit.getType() != HitResult.Type.MISS && !thisBlock && hit.getLocation().subtract(corner).distanceTo(eye) < best) {
			return null;
		}
		return new BrewingAim.Aim(pos.immutable(), target);
	}

	private double ingredientHeight(final State state) {
		double bob = Math.sin(state.time / 10.0) * 0.03;
		return BrewingLayout.INGREDIENT_HEIGHT + bob - BrewingLayout.INGREDIENT_SINK * state.dissolve;
	}

	// ---- Submit ----------------------------------------------------------------------------------

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (!state.on) {
			return;
		}
		this.submitFuel(state, poseStack, collector);
		if (!state.ingredient.isEmpty()) {
			this.submitIngredient(state, poseStack, collector);
		}
		if (!state.powder.isEmpty()) {
			this.submitPowder(state, poseStack, collector);
		}
		if (state.label != null) {
			this.submitLabel(state.label, state.labelAt, poseStack, collector, camera);
		}
	}

	/** Covers the rod with its own texture: lit up to the fuel left, greyed out above. */
	private void submitFuel(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		TextureAtlasSprite sprite = this.sprites.get(STAND);
		float fuelTop = ROD_BOTTOM + (ROD_TOP - ROD_BOTTOM) * state.fuelLeft;
		int light = state.lightCoords;
		collector.submitCustomGeometry(poseStack, BLOCK_ATLAS, (pose, buffer) -> {
			if (fuelTop > ROD_BOTTOM) {
				rod(buffer, pose, sprite, ROD_BOTTOM, fuelTop, -1, LightCoordsUtil.FULL_BRIGHT, false);
			}
			if (fuelTop < ROD_TOP) {
				rod(buffer, pose, sprite, fuelTop, ROD_TOP, DRAINED, light, true);
			}
		});
	}

	/** The rod's 4 sides from {@code y0} to {@code y1} (pixels), a hair outside the real rod, and its top if asked. */
	private static void rod(
		final VertexConsumer buffer, final PoseStack.Pose pose, final TextureAtlasSprite sprite, final float y0, final float y1, final int color,
		final int light, final boolean top
	) {
		// Far enough outside the real rod that the two never flicker into each other.
		float lo = (7.0F - 0.06F) * PX;
		float hi = (9.0F + 0.06F) * PX;
		float b = y0 * PX;
		float t = y1 * PX;
		// The texture shows the rod in columns 7-9; row 16 - y is height y.
		float u0 = sprite.getU(7.0F / 16.0F);
		float u1 = sprite.getU(9.0F / 16.0F);
		float vTop = sprite.getV((16.0F - y1) / 16.0F);
		float vBottom = sprite.getV((16.0F - y0) / 16.0F);
		quad(buffer, pose, color, light, 0, 0, -1, lo, b, lo, hi, b, lo, hi, t, lo, lo, t, lo, u1, u0, vBottom, vTop);  // north
		quad(buffer, pose, color, light, 0, 0, 1, hi, b, hi, lo, b, hi, lo, t, hi, hi, t, hi, u1, u0, vBottom, vTop);  // south
		quad(buffer, pose, color, light, -1, 0, 0, lo, b, hi, lo, b, lo, lo, t, lo, lo, t, hi, u1, u0, vBottom, vTop); // west
		quad(buffer, pose, color, light, 1, 0, 0, hi, b, lo, hi, b, hi, hi, t, hi, hi, t, lo, u1, u0, vBottom, vTop);  // east
		if (top) {
			float v0 = sprite.getV(7.0F / 16.0F);
			float v1 = sprite.getV(9.0F / 16.0F);
			float cap = t + 0.06F * PX;
			quad(buffer, pose, color, light, 0, 1, 0, lo, cap, lo, lo, cap, hi, hi, cap, hi, hi, cap, lo, u0, u1, v0, v1);
		}
	}

	/** One quad, corners counter-clockwise seen from outside: bottom-left, bottom-right, top-right, top-left. */
	private static void quad(
		final VertexConsumer buffer, final PoseStack.Pose pose, final int color, final int light, final float nx, final float ny, final float nz,
		final float x0, final float y0, final float z0, final float x1, final float y1, final float z1,
		final float x2, final float y2, final float z2, final float x3, final float y3, final float z3,
		final float uLeft, final float uRight, final float vBottom, final float vTop
	) {
		buffer.addVertex(pose, x0, y0, z0).setColor(color).setUv(uLeft, vBottom).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		buffer.addVertex(pose, x1, y1, z1).setColor(color).setUv(uRight, vBottom).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		buffer.addVertex(pose, x2, y2, z2).setColor(color).setUv(uRight, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		buffer.addVertex(pose, x3, y3, z3).setColor(color).setUv(uLeft, vTop).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
	}

	/** Small, turning and bobbing above the rod; shrinks away as it brews (and turns faster). */
	private void submitIngredient(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		boolean hovered = state.hovered == BrewingLayout.INGREDIENT;
		float dissolved = 1.0F - (1.0F - BrewingLayout.DISSOLVED_SCALE) * state.dissolve;
		float size = BrewingLayout.INGREDIENT_SIZE * dissolved * (hovered ? HOVERED_GROWTH : 1.0F);
		float spin = state.time / (state.brewProgress < 0.0F ? 20.0F : 8.0F);
		poseStack.pushPose();
		poseStack.translate(0.5, this.ingredientHeight(state), 0.5);
		poseStack.rotate(Axis.YP, spin);
		poseStack.scale(size, size, size);
		state.ingredient.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** Leaning against the rod's foot on the viewer's side, facing them, with its count. */
	private void submitPowder(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		poseStack.pushPose();
		poseStack.translate(0.5F, ROD_BOTTOM * PX + POWDER_SIZE / 2.0F, 0.5F);
		poseStack.rotate(Axis.YP, state.towardViewer);
		poseStack.translate(0.0F, 0.0F, 1.6F * PX + ItemCountText.frontDepth(state.powder, POWDER_SIZE));
		poseStack.pushPose();
		poseStack.scale(POWDER_SIZE, POWDER_SIZE, POWDER_SIZE);
		FacingItems.faceFront(poseStack);
		state.powder.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
		if (state.powderCount > 1) {
			ItemCountText.submit(poseStack, collector, this.font, state.powder, state.powderCount, POWDER_SIZE, state.lightCoords);
		}
		poseStack.popPose();
	}

	/** The aimed-at bottle's or ingredient's name, facing the camera like a name tag. */
	private void submitLabel(final Component label, final Vec3 at, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		FormattedCharSequence text = label.getVisualOrderText();
		poseStack.pushPose();
		poseStack.translate(at.x, at.y, at.z);
		poseStack.rotate(camera.orientation);
		poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE); // text is drawn with y going down
		collector.submitText(
			poseStack, -this.font.width(text) / 2.0F, -this.font.lineHeight, text, false, Font.DisplayMode.NORMAL,
			LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0x40000000, 0
		);
		poseStack.popPose();
	}
}
