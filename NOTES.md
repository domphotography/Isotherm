# Progress notes
Run Gradle through `./dev.sh <task>` (uses the project-local JDK 25 in `.tools/jdk`, git-ignored).

## Design
- `sim/` is pure Java (no Minecraft): `HeatKernel` = one step of one 16³ section, `HeatGrid` = sparse sections, sleeping, budget.
- Values are deviations from ambient (°C), so an undisturbed world costs nothing.
- All numbers live in `src/main/resources/hotcoldwhat-balance.json5` (copied to `config/`).

## Status
- [x] Heat kernel + unit tests (`./dev.sh test`)
- [ ] World integration, persistence
- [ ] Player effects, thirst, thermals
- [ ] Thermometers, overlay, settings menu
- [ ] In-game tests, performance, screenshots, GUIDE.md
