package dev.isotherm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.isotherm.Isotherm;
import dev.isotherm.block.ModContent;
import dev.isotherm.block.ThermometerBlock;
import dev.isotherm.block.ThermometerBlockEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws what moves: the mercury column and the digits. Everything else is an ordinary block model. */
public class ThermometerRenderer implements BlockEntityRenderer<ThermometerBlockEntity, ThermometerRenderer.State> {
	/** Must match the scale painted on the texture: 10 pixels for 100 degrees, 0 °C at pixel 8. */
	private static final float COLUMN_BOTTOM = 3.5F;
	private static final float COLUMN_ZERO = 8;
	private static final float PIXELS_PER_DEGREE = 0.1F;
	private static final float LOWEST = -40;
	private static final float HIGHEST = 60;
	private static final Identifier MERCURY = Isotherm.id("textures/block/mercury.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int DIGIT_COLOR = 0xFF7CFFB0;

	private static final int THERMOSTAT_ON = 0xFFFFB030;
	private static final int THERMOSTAT_OFF = 0xFF4E9A70;

	private final Font font;

	public static class State extends BlockEntityRenderState {
		float yRot;
		boolean digital;
		float temperature;
		@Nullable Integer setPoint;
		boolean powered;
	}

	public ThermometerRenderer(BlockEntityRendererProvider.Context context) {
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
			ThermometerBlockEntity thermometer, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking
	) {
		BlockEntityRenderer.super.extractRenderState(thermometer, state, partialTicks, camera, breaking);
		state.yRot = 180 - thermometer.getBlockState().getValue(ThermometerBlock.FACING).toYRot();
		state.digital = thermometer.getBlockState().is(ModContent.DIGITAL_THERMOMETER);
		state.setPoint = thermometer.setPoint();
		state.powered = thermometer.getBlockState().getValue(ThermometerBlock.POWERED);
		state.temperature = state.digital ? thermometer.temperature() : thermometer.shown(partialTicks);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (Float.isNaN(state.temperature)) {
			return;
		}

		pose.pushPose();
		pose.translate(0.5F, 0, 0.5F);
		pose.rotateDegrees(Axis.YP, state.yRot);
		pose.translate(-0.5F, 0, -0.5F);
		if (state.digital) {
			this.digits(state, pose, collector);
		} else {
			float top = COLUMN_ZERO + Math.clamp(state.temperature, LOWEST, HIGHEST) * PIXELS_PER_DEGREE;
			int light = state.lightCoords;
			collector.submitCustomGeometry(pose, RenderTypes.entitySolid(MERCURY), (p, buffer) ->
					column(p, buffer, 7.5F / 16, 8.5F / 16, COLUMN_BOTTOM / 16, top / 16, 14.4F / 16, 15 / 16F, light));
		}

		pose.popPose();
	}

	private void digits(State state, PoseStack pose, SubmitNodeCollector collector) {
		String text = ClientSettings.format(state.temperature);
		int width = this.font.width(text);
		float scale = Math.min(0.016F, 0.6F / width);
		pose.translate(0.5F, 0.5F, 13.95F / 16);
		pose.rotateDegrees(Axis.YP, 180);
		pose.scale(scale, -scale, scale);
		if (state.setPoint != null) {
			// The set temperature below, in amber while the thermostat is on.
			String set = "≥" + ClientSettings.format(state.setPoint);
			pose.pushPose();
			pose.translate(0, 5.5F, 0);
			pose.scale(0.6F, 0.6F, 1);
			collector.submitText(
					pose, -this.font.width(set) / 2F, 0, Component.literal(set).getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT,
					state.powered ? THERMOSTAT_ON : THERMOSTAT_OFF, 0, 0);
			pose.popPose();
			pose.translate(0, -3, 0);
		}

		collector.submitText(
				pose, -width / 2F, -3.5F, Component.literal(text).getVisualOrderText(), false, Font.DisplayMode.POLYGON_OFFSET, FULL_BRIGHT, DIGIT_COLOR, 0, 0);
	}

	private static void column(PoseStack.Pose p, VertexConsumer b, float x0, float x1, float y0, float y1, float z0, float z1, int light) {
		// Front, top and the two sides; back and bottom are never seen.
		quad(p, b, light, 0, 0, -1, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
		quad(p, b, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
		quad(p, b, light, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
		quad(p, b, light, 1, 0, 0, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
	}

	private static void quad(PoseStack.Pose p, VertexConsumer b, int light, float nx, float ny, float nz, float... v) {
		for (int i = 0; i < 4; i++) {
			b.addVertex(p, v[i * 3], v[i * 3 + 1], v[i * 3 + 2]).setColor(-1).setUv(i == 0 || i == 3 ? 0 : 1, i < 2 ? 1 : 0)
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
		}
	}
}
