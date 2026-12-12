package com.matheus.nouimod.client.render;

import com.matheus.nouimod.client.loom.LoomPreviews;
import com.matheus.nouimod.loom.LoomBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.banner.BannerFlagModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Looms: the banner lying flat on top (its top toward the back, so it reads the right way up
 * from the front), and, while you hold a dye, a preview of the banner with each pattern you
 * could add in that color, floating above in an arc (see {@link LoomPreviews}). The one you aim
 * at grows and shows its name.
 *
 * <p>Banners are drawn with vanilla's own flag model and pattern layers, the way the loom
 * screen draws its result.
 */
public class LoomRenderer implements BlockEntityRenderer<LoomBlockEntity, LoomRenderer.State> {
	/** A banner's flag in the model is 20 by 40 pixels; on the loom it's 14 pixels long. */
	private static final float FLAT_SCALE = (14.0F / 16.0F) / (40.0F / 16.0F);
	private static final float PREVIEW_SCALE = LoomPreviews.WIDTH / (20.0F / 16.0F);
	private static final float HOVERED_GROWTH = 1.35F;
	private static final float HOVERED_OUT = 0.05F;
	private static final float TEXT_SCALE = 0.014F;
	private static final double PREVIEW_RANGE = 8.0;

	public static class State extends BlockEntityRenderState {
		public boolean hasBanner;
		public DyeColor baseColor = DyeColor.WHITE;
		public BannerPatternLayers layers = BannerPatternLayers.EMPTY;
		public final ItemStackRenderState patternItem = new ItemStackRenderState();
		public Direction front = Direction.NORTH;
		public int topLight;
		/** The previews: the banner with each pattern added. */
		public final List<BannerPatternLayers> previews = new ArrayList<>();
		public List<LoomPreviews.Spot> spots = List.of();
		public int hovered = -1;
		public @Nullable Component label;
	}

	private final BannerFlagModel flag;
	private final ItemModelResolver itemModelResolver;
	private final SpriteGetter sprites;
	private final Font font;

	public LoomRenderer(final BlockEntityRendererProvider.Context context) {
		this.flag = new BannerFlagModel(context.bakeLayer(ModelLayers.STANDING_BANNER_FLAG));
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
		final LoomBlockEntity loom, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(loom, state, partialTicks, cameraPosition, breakProgress);
		Level level = loom.getLevel();
		BlockPos pos = loom.getBlockPos();
		ItemStack banner = loom.banner();
		ItemStack patternItem = loom.patternItem();
		int seed = (int) pos.asLong();
		this.itemModelResolver.updateForTopItem(state.patternItem, patternItem, ItemDisplayContext.FIXED, level, null, seed);
		state.previews.clear();
		state.spots = List.of();
		state.hovered = -1;
		state.label = null;
		if (level != null) {
			state.topLight = LightCoordsUtil.getLightCoords(level, pos.above());
		}
		state.front = loom.getBlockState().getValue(LoomBlock.FACING);
		state.hasBanner = banner.getItem() instanceof BannerItem && level != null;
		if (!state.hasBanner) {
			LoomPreviews.clear(pos);
			return;
		}
		state.baseColor = ((BannerItem) banner.getItem()).getColor();
		state.layers = banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);

		// The previews, while the player holds a dye and the banner has room for another layer.
		LocalPlayer player = Minecraft.getInstance().player;
		ItemStack dye = player != null ? player.getMainHandItem() : ItemStack.EMPTY;
		if (player == null || !LoomBlockEntity.isDye(dye) || LoomBlockEntity.layerCount(banner) >= LoomBlockEntity.MAX_LAYERS
			|| player.distanceToSqr(Vec3.atCenterOf(pos)) > PREVIEW_RANGE * PREVIEW_RANGE) {
			LoomPreviews.clear(pos);
			return;
		}
		DyeColor color = dye.get(DataComponents.DYE);
		ItemStack selectedPatternItem = patternItem.isEmpty() ? LoomBlockEntity.patternItem(player) : patternItem;
		List<Holder<BannerPattern>> patterns = LoomBlockEntity.selectablePatterns(level.registryAccess(), selectedPatternItem);
		for (Holder<BannerPattern> pattern : patterns) {
			state.previews.add(new BannerPatternLayers.Builder().addAll(state.layers).add(pattern, color).build());
		}
		Vec3 eye = player.getEyePosition(partialTicks);
		state.spots = LoomPreviews.spots(pos, patterns.size(), eye);
		double[] aim = LoomPreviews.aimedAt(state.spots, eye, player.getViewVector(partialTicks), player.blockInteractionRange() + 3.0);
		// Something solid in front of the preview gets the click instead.
		HitResult hit = Minecraft.getInstance().hitResult;
		if (aim != null && hit != null && hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceTo(eye) < aim[1]) {
			aim = null;
		}
		if (aim == null) {
			LoomPreviews.clear(pos);
			return;
		}
		state.hovered = (int) aim[0];
		Holder<BannerPattern> pattern = patterns.get(state.hovered);
		LoomPreviews.set(new LoomPreviews.Aim(pos.immutable(), pattern));
		state.label = Component.translatable(pattern.value().translationKey() + "." + color.getName());
	}

	// ---- Submit ----------------------------------------------------------------------------------

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (!state.hasBanner && state.patternItem.isEmpty()) {
			return;
		}
		if (state.hasBanner) {
			this.submitFlatBanner(state, poseStack, collector);
		}
		this.submitPatternItem(state, poseStack, collector);
		if (!state.hasBanner) {
			return;
		}
		Vec3 corner = Vec3.atLowerCornerOf(state.blockPos);
		double top = 0.0;
		for (LoomPreviews.Spot spot : state.spots) {
			top = Math.max(top, spot.centre().y - corner.y);
		}
		for (int i = 0; i < state.previews.size() && i < state.spots.size(); i++) {
			LoomPreviews.Spot spot = state.spots.get(i);
			boolean hovered = i == state.hovered;
			float scale = PREVIEW_SCALE * (hovered ? HOVERED_GROWTH : 1.0F);
			Vec3 at = spot.centre().subtract(corner).add(spot.front().scale(hovered ? HOVERED_OUT : 0.0));
			poseStack.pushPose();
			poseStack.translate(at.x, at.y, at.z);
			// Model x -> the preview's right, model y (down the flag) -> down, the flag's front (-z) -> toward the viewer.
			Vector3f right = vector(spot.right()).mul(scale);
			Vector3f down = new Vector3f(0.0F, -scale, 0.0F);
			Vector3f back = vector(spot.front()).mul(-scale);
			poseStack.mulPose(new Matrix4f().set(new Matrix3f(right, down, back)));
			poseStack.translate(0.0F, 24.0F / 16.0F, 1.5F / 16.0F); // the flag's middle
			this.submitBanner(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, state.baseColor, state.previews.get(i));
			poseStack.popPose();
			if (hovered && state.label != null) {
				// Above the top row, so it never covers another preview.
				this.submitLabel(state.label, new Vec3(at.x, top + LoomPreviews.HEIGHT * HOVERED_GROWTH / 2.0 + 0.06, at.z), poseStack, collector, camera);
			}
		}
	}

	private void submitPatternItem(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		if (state.patternItem.isEmpty()) {
			return;
		}
		Direction back = state.front.getOpposite();
		poseStack.pushPose();
		poseStack.translate(0.5F, 1.04F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, 180.0F - back.toYRot());
		poseStack.rotateDegrees(Axis.XP, -90.0F);
		FacingItems.faceFront(poseStack);
		poseStack.scale(0.14F, 0.14F, 0.14F);
		state.patternItem.submit(poseStack, collector, state.topLight, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
	}

	/** Lying on the loom, its top toward the loom's back. */
	private void submitFlatBanner(final State state, final PoseStack poseStack, final SubmitNodeCollector collector) {
		Direction front = state.front;
		// Right as seen from the front, toward the front, and (completing the turn) down.
		Vector3f right = new Vector3f(front.getStepZ(), 0.0F, -front.getStepX());
		Vector3f toFront = new Vector3f(front.getStepX(), 0.0F, front.getStepZ());
		Vector3f down = new Vector3f(right).cross(toFront);
		poseStack.pushPose();
		poseStack.translate(0.5F, 1.0F + 1.0F / 256.0F, 0.5F);
		poseStack.mulPose(new Matrix4f().set(new Matrix3f(right.mul(FLAT_SCALE), toFront.mul(FLAT_SCALE), down.mul(FLAT_SCALE))));
		poseStack.translate(0.0F, 24.0F / 16.0F, 1.0F / 16.0F); // the flag's middle, its back resting on the loom
		this.submitBanner(poseStack, collector, state.topLight, state.baseColor, state.layers);
		poseStack.popPose();
	}

	/** The flag and its patterns, the way vanilla's loom screen draws its result. */
	private void submitBanner(final PoseStack poseStack, final SubmitNodeCollector collector, final int light, final DyeColor base, final BannerPatternLayers layers) {
		collector.submitModel(this.flag, 0.0F, poseStack, light, OverlayTexture.NO_OVERLAY, -1, Sheets.BANNER_BASE, this.sprites, 0);
		BannerRenderer.submitPatterns(this.sprites, poseStack, collector, light, OverlayTexture.NO_OVERLAY, this.flag, 0.0F, true, base, layers);
	}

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

	private static Vector3f vector(final Vec3 v) {
		return new Vector3f((float) v.x, (float) v.y, (float) v.z);
	}
}
