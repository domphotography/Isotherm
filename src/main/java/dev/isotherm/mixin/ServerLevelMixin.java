package dev.isotherm.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.isotherm.ModRules;
import dev.isotherm.world.WorldHeat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	/** No new ice or snow where something keeps the place warm, or it would thaw and return forever. */
	@ModifyExpressionValue(method = "tickPrecipitation", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"),
			@At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z")
	})
	private boolean isotherm$tooWarm(boolean freezes, @Local(argsOnly = true) BlockPos pos) {
		ServerLevel self = (ServerLevel) (Object) this;
		return freezes && !(ModRules.on(self, ModRules.MELTING) && WorldHeat.of(self).keptWarm(pos));
	}
}
