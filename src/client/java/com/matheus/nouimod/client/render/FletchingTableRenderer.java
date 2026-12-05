package com.matheus.nouimod.client.render;

import com.matheus.nouimod.fletching.FletchingTableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Fletching tables: the arrows lying on top (a few, fanned out, more as there are more; they
 * stay the way they were put down), and a
 * label above saying how many.
 */
public class FletchingTableRenderer implements BlockEntityRenderer<FletchingTableBlockEntity, FletchingTableRenderer.State> {
	private static final float ARROW_SIZE = 0.6F;
	/** Up to this many arrows are drawn, fanned out; one per this many in the stack. */
	private static final int MAX_DRAWN = 4;
	private static final int PER_DRAWN = 16;
	private static final float LABEL_HEIGHT = 1.35F;
	private static final float TEXT_SCALE = 0.016F;
	private static final double LABEL_RANGE = 8.0;

	public static class State extends BlockEntityRenderState {
		public final ItemStackRenderState arrows = new ItemStackRenderState();
		public int drawn;
		public int topLight;
		/** Which way the arrows lie (radians), fixed when they were put down. */
		public float yaw;
		public @Nullable Component label;
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public FletchingTableRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final FletchingTableBlockEntity table, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(table, state, partialTicks, cameraPosition, breakProgress);
		Level level = table.getLevel();
		BlockPos pos = table.getBlockPos();
		ItemStack arrows = table.arrows();
		this.itemModelResolver.updateForTopItem(state.arrows, arrows, ItemDisplayContext.FIXED, level, null, (int) pos.asLong());
		state.label = null;
		if (arrows.isEmpty() || level == null) {
			return;
		}
		state.drawn = Math.min(MAX_DRAWN, 1 + (arrows.getCount() - 1) / PER_DRAWN);
		state.topLight = LightCoordsUtil.getLightCoords(level, pos.above());
		state.yaw = table.arrowsYaw();
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && player.distanceToSqr(Vec3.atCenterOf(pos)) <= LABEL_RANGE * LABEL_RANGE) {
			state.label = arrows.getHoverName().copy().append(" ×" + arrows.getCount());
		}
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.arrows.isEmpty()) {
			return;
		}
		for (int i = 0; i < state.drawn; i++) {
			poseStack.pushPose();
			poseStack.translate(0.5F, 1.0F + (i + 1) / 256.0F, 0.5F);
			// Pointing away from whoever put them down, fanned out a little.
			poseStack.rotate(Axis.YP, state.yaw + (i - (state.drawn - 1) / 2.0F) * 0.25F);
			poseStack.rotateDegrees(Axis.XP, -90.0F); // lay it flat, face up
			poseStack.rotateDegrees(Axis.ZP, 45.0F);  // the arrow sprite is diagonal; straighten it
			poseStack.scale(ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
			state.arrows.submit(poseStack, collector, state.topLight, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
		if (state.label != null) {
			FormattedCharSequence text = state.label.getVisualOrderText();
			poseStack.pushPose();
			poseStack.translate(0.5F, LABEL_HEIGHT, 0.5F);
			poseStack.rotate(camera.orientation);
			poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE); // text is drawn with y going down
			collector.submitText(
				poseStack, -this.font.width(text) / 2.0F, -this.font.lineHeight, text, false, Font.DisplayMode.NORMAL,
				LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0x40000000, 0
			);
			poseStack.popPose();
		}
	}
}
