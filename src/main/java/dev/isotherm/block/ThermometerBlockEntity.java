package dev.isotherm.block;

import dev.isotherm.Balance;
import dev.isotherm.world.WorldHeat;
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
import org.jspecify.annotations.Nullable;

public class ThermometerBlockEntity extends BlockEntity {
	private float temperature = Float.NaN;
	private int strength;
	/** Temperature from which a digital thermometer gives a signal, or null if it has not been set. */
	private @Nullable Integer setPoint;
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

	public int strength() {
		return this.strength;
	}

	public @Nullable Integer setPoint() {
		return this.setPoint;
	}

	/** The first press sets the thermostat to the present temperature. */
	void adjust(int degrees) {
		if (this.setPoint == null) {
			this.setPoint = Float.isNaN(this.temperature) ? 20 : Math.round(this.temperature);
		} else {
			this.setPoint = Math.clamp(this.setPoint + degrees, -60, 1200);
		}

		this.setChanged();
		this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
		this.updateSignals();
	}

	private void updateSignals() {
		Balance.Redstone rules = Balance.get().redstone;
		int now = rules.strength(this.temperature);
		if (now != this.strength) {
			this.strength = now;
			this.level.updateNeighbourForOutputSignal(this.worldPosition, this.getBlockState().getBlock());
		}

		BlockState state = this.getBlockState();
		boolean on = state.getValue(ThermometerBlock.POWERED);
		boolean wanted = this.setPoint != null && this.temperature >= this.setPoint - (on ? rules.thermostatMargin() : 0);
		if (on != wanted) {
			BlockState changed = state.setValue(ThermometerBlock.POWERED, wanted);
			this.level.setBlock(this.worldPosition, changed, Block.UPDATE_ALL);
			ThermometerBlock.updateNeighbours(changed, this.level, this.worldPosition);
		}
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
				thermometer.updateSignals();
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
		this.strength = Balance.get().redstone.strength(this.temperature);
		this.setPoint = input.getInt("set_point").orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!Float.isNaN(this.temperature)) {
			output.putFloat("temperature", this.temperature);
		}

		if (this.setPoint != null) {
			output.putInt("set_point", this.setPoint);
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
