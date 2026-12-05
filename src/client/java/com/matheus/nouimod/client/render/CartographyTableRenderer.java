package com.matheus.nouimod.client.render;

import com.matheus.nouimod.cartography.CartographyTableBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws the map on a cartography table laid flat across the top, the way it looks in your hand:
 * the paper with its border and the checkerboard where nothing's been explored, the picture and
 * its markers on top. North on the map points north in the world, so it lines up with the land
 * around you.
 */
public class CartographyTableRenderer implements BlockEntityRenderer<CartographyTableBlockEntity, CartographyTableRenderer.State> {
	/** How much of the top the paper covers, in blocks (leaves a 1 pixel border of table). */
	private static final float PAPER_SIZE = 14.0F / 16.0F;
	/** The paper held maps are drawn on: border, and checkerboard where nothing's explored. */
	private static final RenderType PAPER = RenderTypes.text(Identifier.withDefaultNamespace("textures/map/map_background_checkerboard.png"));
	/** In map pixels, the paper sticks out 7 past the 128 x 128 picture on every side (like in your hand). */
	private static final float PAPER_BORDER = 7.0F;
	/** Just above the surface, so it doesn't flicker into it. */
	private static final float LIFT = 1.0F / 256.0F;

	public static class State extends BlockEntityRenderState {
		public final MapRenderState map = new MapRenderState();
		/** Whether there's a map on the table (the paper is drawn). */
		public boolean hasMap;
		/** Whether its picture has arrived (it's drawn on the paper). */
		public boolean hasPicture;
		/** The light just above the table (the table itself is solid, so it's dark inside). */
		public int topLight;
	}

	public CartographyTableRenderer(final BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final CartographyTableBlockEntity table, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(table, state, partialTicks, cameraPosition, breakProgress);
		state.hasMap = false;
		state.hasPicture = false;
		Level level = table.getLevel();
		MapId id = table.map().get(DataComponents.MAP_ID);
		if (level == null || id == null) {
			return;
		}
		state.hasMap = true;
		state.topLight = LightCoordsUtil.getLightCoords(level, table.getBlockPos().above());
		// Arrives from the server shortly after you come near (see CartographyTableBlockEntity.serverTick).
		MapItemSavedData data = level.getMapData(id);
		if (data != null) {
			Minecraft.getInstance().getMapRenderer().extractRenderState(id, data, state.map);
			state.hasPicture = true;
		}
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		if (!state.hasMap) {
			return;
		}
		poseStack.pushPose();
		poseStack.translate(0.5F, 1.0F + LIFT, 0.5F);
		// The map is drawn with x to the right and y down the picture, seen from -z. Turned so the
		// picture's right is east, its bottom is south, and it's seen from above.
		poseStack.rotateDegrees(Axis.XP, 90.0F);
		float scale = PAPER_SIZE / (MapRenderer.WIDTH + 2.0F * PAPER_BORDER);
		poseStack.scale(scale, scale, scale);
		poseStack.translate(-MapRenderer.WIDTH / 2.0F, -MapRenderer.HEIGHT / 2.0F, 0.0F);
		// The paper, then the picture just in front of it (the map renderer draws it at z -0.01).
		int light = state.topLight;
		float low = -PAPER_BORDER;
		float high = MapRenderer.WIDTH + PAPER_BORDER;
		collector.submitCustomGeometry(poseStack, PAPER, (pose, buffer) -> {
			buffer.addVertex(pose, low, high, 0.0F).setColor(-1).setUv(0.0F, 1.0F).setLight(light);
			buffer.addVertex(pose, high, high, 0.0F).setColor(-1).setUv(1.0F, 1.0F).setLight(light);
			buffer.addVertex(pose, high, low, 0.0F).setColor(-1).setUv(1.0F, 0.0F).setLight(light);
			buffer.addVertex(pose, low, low, 0.0F).setColor(-1).setUv(0.0F, 0.0F).setLight(light);
		});
		if (state.hasPicture) {
			Minecraft.getInstance().getMapRenderer().render(state.map, poseStack, collector, false, light);
		}
		poseStack.popPose();
	}
}
