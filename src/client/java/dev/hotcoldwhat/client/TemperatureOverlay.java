package dev.hotcoldwhat.client;

import dev.hotcoldwhat.net.Payloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Writes the temperature on every nearby block and into every nearby air space. */
public final class TemperatureOverlay {
	/** Labels on blocks are larger than those in the air, which are also see-through. */
	private static final float SOLID_SCALE = 0.3F;
	private static final float AIR_SCALE = 0.2F;
	private static Payloads.@Nullable Overlay data;
	private static int requested;

	private TemperatureOverlay() {
	}

	static void reset() {
		data = null;
		requested = 0;
	}

	static void received(Payloads.Overlay overlay) {
		if (requested > 0) {
			data = overlay;
		}
	}

	/** Last reading for a block, or NaN if the overlay does not cover it. */
	public static float at(BlockPos pos) {
		Payloads.Overlay d = data;
		if (d == null) {
			return Float.NaN;
		}

		int r = d.radius();
		int x = pos.getX() - d.center().getX() + r;
		int y = pos.getY() - d.center().getY() + r;
		int z = pos.getZ() - d.center().getZ() + r;
		int side = 2 * r + 1;
		if (x < 0 || y < 0 || z < 0 || x >= side || y >= side || z >= side) {
			return Float.NaN;
		}

		return d.tenths()[(y * side + z) * side + x] / 10F;
	}

	static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			return;
		}

		int wanted = ClientSettings.overlay ? ClientSettings.overlayRadius : 0;
		if (wanted != requested && ClientPlayNetworking.canSend(Payloads.OverlayRequest.TYPE)) {
			requested = wanted;
			ClientPlayNetworking.send(new Payloads.OverlayRequest(wanted));
			if (wanted == 0) {
				data = null;
			}
		}

		Payloads.Overlay d = data;
		if (d == null || client.gui.hud.isHidden()) {
			return;
		}

		ClientLevel level = client.level;
		Vec3 eye = client.gameRenderer.mainCamera().position();
		int r = d.radius();
		for (BlockPos pos : BlockPos.betweenClosed(d.center().offset(-r, -r, -r), d.center().offset(r, r, r))) {
			float t = at(pos);
			BlockState state = level.getBlockState(pos);
			Vec3 middle = Vec3.atCenterOf(pos);
			if (state.getShape(level, pos).isEmpty() && state.getFluidState().isEmpty()) {
				if (middle.distanceToSqr(eye) > 4) {
					label(t, middle, AIR_SCALE, 0xA0);
				}
			} else {
				Vec3 spot = visibleSpot(level, pos, state, middle, eye);
				if (spot != null) {
					label(t, spot, SOLID_SCALE, 0xFF);
				}
			}
		}
	}

	/** Just in front of the open face that is turned most towards the viewer; null if all such faces are covered. */
	private static @Nullable Vec3 visibleSpot(ClientLevel level, BlockPos pos, BlockState state, Vec3 middle, Vec3 eye) {
		Vec3 toEye = eye.subtract(middle);
		if (!state.isSolidRender()) {
			return middle.add(toEye.normalize().scale(0.6));
		}

		Direction best = null;
		double bestDot = 0.5;
		for (Direction d : Direction.values()) {
			double dot = toEye.x * d.getStepX() + toEye.y * d.getStepY() + toEye.z * d.getStepZ();
			if (dot > bestDot && !level.getBlockState(pos.relative(d)).isSolidRender()) {
				best = d;
				bestDot = dot;
			}
		}

		return best == null ? null : middle.add(best.getStepX() * 0.56, best.getStepY() * (best == Direction.UP ? 0.68 : 0.62), best.getStepZ() * 0.56);
	}

	private static void label(float celsius, Vec3 at, float scale, int alpha) {
		String text = Integer.toString(Math.round(ClientSettings.inUnit(celsius))) + "°";
		Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(ARGB.color(alpha, ClientSettings.color(celsius))).withScale(scale));
	}
}
