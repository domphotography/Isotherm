package dev.hotcoldwhat.net;

import dev.hotcoldwhat.Balance;
import dev.hotcoldwhat.ModRules;
import dev.hotcoldwhat.block.ModContent;
import dev.hotcoldwhat.player.PlayerClimate;
import dev.hotcoldwhat.world.WorldHeat;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ModNetworking {
	private ModNetworking() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Payloads.Status.TYPE, Payloads.Status.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.Infrared.TYPE, Payloads.Infrared.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.Overlay.TYPE, Payloads.Overlay.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.OverlayRequest.TYPE, Payloads.OverlayRequest.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Payloads.Glow.TYPE, Payloads.Glow.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.SetSeasonLength.TYPE, Payloads.SetSeasonLength.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Payloads.SetRule.TYPE, Payloads.SetRule.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payloads.OverlayRequest.TYPE, (payload, context) ->
				PlayerClimate.of(context.player()).overlayRadius = Math.clamp(payload.radius(), 0, Payloads.OverlayRequest.MAX_RADIUS));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.SetSeasonLength.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (mayChangeRules(player)) {
				player.level().getGameRules().set(ModRules.SEASON_LENGTH, Math.clamp(payload.days(), 1, 1000), context.server());
				PlayerClimate.of(player).sendStatus(player);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Payloads.SetRule.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (mayChangeRules(player) && payload.rule() >= 0 && payload.rule() < ModRules.ALL.size()) {
				player.level().getGameRules().set(ModRules.ALL.get(payload.rule()), payload.on(), context.server());
				PlayerClimate.of(player).sendStatus(player);
			}
		});
	}

	/** The owner of a singleplayer world, or an operator who could use /gamerule. */
	public static boolean mayChangeRules(ServerPlayer player) {
		return player.level().getServer().isSingleplayerOwner(player.nameAndId()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static void sendOverlay(ServerPlayer player, int radius) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Overlay.TYPE)) {
			return;
		}

		WorldHeat heat = WorldHeat.of(player.level());
		BlockPos center = BlockPos.containing(player.getEyePosition());
		int side = radius * 2 + 1;
		short[] tenths = new short[side * side * side];
		int i = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = -radius; y <= radius; y++) {
			for (int z = -radius; z <= radius; z++) {
				for (int x = -radius; x <= radius; x++) {
					p.setWithOffset(center, x, y, z);
					tenths[i++] = (short) Math.clamp(Math.round(heat.temperature(p) * 10), Short.MIN_VALUE, Short.MAX_VALUE);
				}
			}
		}

		ServerPlayNetworking.send(player, new Payloads.Overlay(center, radius, tenths));
	}

	public static Payloads.Infrared readInfrared(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(Balance.get().infraredRange));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
		if (hit.getType() != HitResult.Type.BLOCK) {
			return new Payloads.Infrared(false, BlockPos.ZERO, 0);
		}

		return new Payloads.Infrared(true, hit.getBlockPos(), WorldHeat.of(player.level()).temperature(hit.getBlockPos()));
	}

	public static void sendInfrared(ServerPlayer player) {
		if (player.isHolding(ModContent.INFRARED_THERMOMETER) && ServerPlayNetworking.canSend(player, Payloads.Infrared.TYPE)) {
			ServerPlayNetworking.send(player, readInfrared(player));
		}
	}
}
