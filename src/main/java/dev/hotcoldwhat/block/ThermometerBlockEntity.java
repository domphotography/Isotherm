package dev.hotcoldwhat.block;

import dev.hotcoldwhat.world.WorldHeat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class ThermometerBlockEntity extends BlockEntity {
	private float temperature = Float.NaN;
	/** Client: the column follows the reading smoothly. */
	private float shown = Float.NaN;
	private float shownBefore = Float.NaN;

	public ThermometerBlockEntity(BlockPos pos, BlockState state) {
		super(ModContent.THERMOMETER, pos, state);
	}

	/** Last reading in °C, or NaN before the first one. */
	public float temperature() {
		return this.temperature;
	}

	public float shown(float partialTicks) {
		return this.shownBefore + (this.shown - this.shownBefore) * partialTicks;
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, ThermometerBlockEntity thermometer) {
		if (level instanceof ServerLevel server && (Float.isNaN(thermometer.temperature) || (level.getGameTime() + pos.asLong()) % 10 == 0)) {
			float now = WorldHeat.of(server).temperature(pos);
			if (!(Math.abs(now - thermometer.temperature) < 0.05F)) {
				thermometer.temperature = now;
				thermometer.setChanged();
				level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
			}
		}
	}

	static void clientTick(Level level, BlockPos pos, BlockState state, ThermometerBlockEntity thermometer) {
		thermometer.shownBefore = thermometer.shown;
		if (Float.isNaN(thermometer.shown)) {
			thermometer.shown = thermometer.shownBefore = thermometer.temperature;
		} else {
			thermometer.shown += (thermometer.temperature - thermometer.shown) * 0.15F;
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.temperature = input.getFloatOr("temperature", Float.NaN);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!Float.isNaN(this.temperature)) {
			output.putFloat("temperature", this.temperature);
		}
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		return this.saveCustomOnly(registries);
	}
}
