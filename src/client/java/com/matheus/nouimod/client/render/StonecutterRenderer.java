package com.matheus.nouimod.client.render;

import com.matheus.nouimod.client.stonecutter.StonecutterHolograms;
import com.matheus.nouimod.stonecutter.StonecutterBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Draws a stonecutter's stack spinning just above the blade, and everything it can be cut into
 * as glowing holograms on an arc above it (see {@link StonecutterHolograms}). The one you aim at
 * grows and shows its name and how many you'd get. Vanilla draws the stonecutter itself.
 */
public class StonecutterRenderer implements BlockEntityRenderer<StonecutterBlockEntity, StonecutterRenderer.State> {
	private static final float INPUT_SIZE = 0.4F;
	/** Height of the spinning stack's centre above the block's bottom (the blade's top is at 1). */
	private static final float INPUT_HEIGHT = 1.2F;
	private static final float HOVERED_GROWTH = 1.3F;
	/** How far the aimed-at hologram comes toward you, in blocks. */
	private static final float HOVERED_OUT = 0.04F;
	private static final float TEXT_SCALE = 0.016F;

	public static class State extends BlockEntityRenderState {
		public final ItemStackRenderState input = new ItemStackRenderState();
		public int inputCount;
		public final List<ItemStackRenderState> options = new ArrayList<>();
		public final List<ItemStack> results = new ArrayList<>();
		public int optionCount;
		public List<StonecutterHolograms.Spot> spots = List.of();
		public int hovered = -1;
		public @Nullable Component label;
		public float time;
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public StonecutterRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final StonecutterBlockEntity stonecutter, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(stonecutter, state, partialTicks, cameraPosition, breakProgress);
		Level level = stonecutter.getLevel();
		LocalPlayer player = Minecraft.getInstance().player;
		BlockPos pos = stonecutter.getBlockPos();
		ItemStack input = stonecutter.input();
		state.input.clear();
		state.results.clear();
		state.optionCount = 0;
		state.spots = List.of();
		state.hovered = -1;
		state.label = null;
		if (level == null || player == null || input.isEmpty()) {
			StonecutterHolograms.clearHovered(pos);
			return;
		}
		state.time = level.getGameTime() + partialTicks;
		int seed = (int) pos.asLong();
		this.itemModelResolver.updateForTopItem(state.input, input, ItemDisplayContext.FIXED, level, null, seed);
		state.inputCount = input.getCount();

		// What it can be cut into, in the vanilla screen's order (the server goes by the same order).
		List<SelectableRecipe.SingleInputEntry<StonecutterRecipe>> entries = level.recipeAccess().stonecutterRecipes().selectByInput(input).entries();
		ContextMap context = SlotDisplayContext.fromLevel(level);
		List<ItemStack> results = state.results;
		for (SelectableRecipe.SingleInputEntry<StonecutterRecipe> entry : entries) {
			results.add(entry.recipe().optionDisplay().resolveForFirstStack(context));
		}
		while (state.options.size() < results.size()) {
			state.options.add(new ItemStackRenderState());
		}
		for (int i = 0; i < results.size(); i++) {
			this.itemModelResolver.updateForTopItem(state.options.get(i), results.get(i), ItemDisplayContext.FIXED, level, null, seed + i + 1);
		}
		state.optionCount = results.size();

		Vec3 eye = player.getEyePosition(partialTicks);
		state.spots = StonecutterHolograms.spots(pos, state.optionCount, eye);
		StonecutterHolograms.Aim aim = StonecutterHolograms.aimedAt(state.spots, eye, player.getViewVector(partialTicks), player.blockInteractionRange());
		// Something solid in front of the hologram (a block or a mob) hides it from the click.
		HitResult hit = Minecraft.getInstance().hitResult;
		if (aim != null && hit != null && hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceTo(eye) < aim.distance()) {
			aim = null;
		}
		if (aim == null) {
			StonecutterHolograms.clearHovered(pos);
			return;
		}
		state.hovered = aim.index();
		StonecutterHolograms.setHovered(pos, aim.index(), aim.distance());
		// Sneaking cuts the whole stack, so show what that makes.
		ItemStack result = results.get(aim.index());
		int count = result.getCount() * (player.isShiftKeyDown() ? input.getCount() : 1);
		state.label = result.getHoverName().copy().append(" ×" + count);
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (state.input.isEmpty()) {
			return;
		}
		// The stack, turning slowly over the blade.
		poseStack.pushPose();
		poseStack.translate(0.5F, INPUT_HEIGHT, 0.5F);
		poseStack.rotate(Axis.YP, state.time / 20.0F);
		poseStack.pushPose();
		poseStack.scale(INPUT_SIZE, INPUT_SIZE, INPUT_SIZE);
		state.input.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
		poseStack.popPose();
		if (state.inputCount > 1) {
			ItemCountText.submit(poseStack, collector, this.font, state.input, state.inputCount, INPUT_SIZE, state.lightCoords);
		}
		poseStack.popPose();

		// The options, each facing you.
		Vec3 corner = Vec3.atLowerCornerOf(state.blockPos);
		double top = 0.0;
		for (StonecutterHolograms.Spot spot : state.spots) {
			top = Math.max(top, spot.centre().y - corner.y);
		}
		for (int i = 0; i < state.optionCount && i < state.spots.size(); i++) {
			ItemStackRenderState option = state.options.get(i);
			if (option.isEmpty()) {
				continue;
			}
			StonecutterHolograms.Spot spot = state.spots.get(i);
			boolean hovered = i == state.hovered;
			float size = StonecutterHolograms.SIZE * (hovered ? HOVERED_GROWTH : 1.0F);
			Vec3 at = spot.centre().subtract(corner).add(spot.front().scale(hovered ? HOVERED_OUT : 0.0));
			poseStack.pushPose();
			poseStack.translate(at.x, at.y, at.z);
			// x = the hologram's right, y = up, z = toward you.
			poseStack.mulPose(new Matrix4f().set(new Matrix3f(vector(spot.right()), new Vector3f(0.0F, 1.0F, 0.0F), vector(spot.front()))));
			poseStack.scale(size, size, size);
			FacingItems.faceFront(poseStack);
			option.submit(poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();

			if (hovered && state.label != null) {
				// Above the top row, so it never covers another option.
				this.submitLabel(state.label, new Vec3(at.x, top + StonecutterHolograms.SIZE * HOVERED_GROWTH / 2.0 + 0.06, at.z), poseStack, collector, camera);
			}
		}
	}

	/** The aimed-at option's name and count, above the holograms, facing the camera like a name tag. */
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
