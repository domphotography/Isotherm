package dev.hotcoldwhat.sim;

/** Tunable constants of the heat rules. Values come from the balance file; see balance.json for explanations. */
public record SimParams(
		float airMixing, float surfaceSpread, float convection, float convectionFullAt, float airStill, float airToSolid, float ceilingFactor,
		float sourceSideways, float sourceContact, float sourceCrust,
		float openAirLoss, float shelteredLoss, float solidLoss,
		float settleDelta, int settleSteps, float steadyDrift, int steadySteps, float spreadThreshold
) {
	/** Largest share of a non-air cell's heat that may cross one face per step; 6 faces must stay below 1. */
	static final float MAX_SHARE = 0.16F;
	/** The same limit for air. */
	static final float MAX_AIR_SHARE = 0.12F;

	public SimParams {
		airMixing = Math.clamp(airMixing, 0, MAX_AIR_SHARE);
		surfaceSpread = Math.clamp(surfaceSpread, airMixing, MAX_AIR_SHARE);
		airStill = Math.clamp(airStill, 0, MAX_AIR_SHARE);
		airToSolid = Math.clamp(airToSolid, 0, MAX_AIR_SHARE);
		sourceSideways = Math.clamp(sourceSideways, 0, 1);
		convection = Math.clamp(convection, 0, 1);
	}
}
