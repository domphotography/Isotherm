<!-- Summary (short field on the page):
Every block and every bit of air has a temperature. Build heat pipes, warm your house, dress for the climate and soar on hot air.
-->

**Every block in the world has a temperature, and so has the air between them.** Heat creeps through metal, rises through the room, gathers under the ceiling and leaks out of the hole in your roof. Once you know how it behaves, you can put it to work.

## What you can do with it

- **Build heat pipes.** Copper carries heat from a lava pit into your house. Wool keeps it there.
- **Survive the climate.** Snowy peaks freeze you without warm clothes or a fire. Deserts make you thirsty; light linen helps.
- **Soar.** Hot air over lava lifts your elytra, and cold air over ice pushes you down.
- **Measure.** Hang up a mercury or digital thermometer, or point an infrared one at any block. The digital one is also a redstone thermostat.
- **See it happen.** Hot rock and metal glow, sand beside lava slowly turns to glass, and snow thaws around a campfire. An optional overlay shows the temperature of every nearby block.

## The world

- All 68 biomes have their own day and night temperatures and blend smoothly into each other.
- Four seasons shift the temperature. Their length is adjustable, and they do not change how the world looks.
- Animals gather where it is comfortable and avoid hot floors.

## Good to know before you install

- **Requires [Fabric API](https://modrinth.com/mod/fabric-api).** On a server, both the server and every player need the mod.
- **Snow and ice that you built with in warm biomes will thaw**, and sand touching lava will turn to glass. Turn *Melting* off in the settings before visiting old builds. Packed and blue ice are safe from the weather.
- Thirst, temperature damage, thermals, seasons and melting can each be switched off: press **H** in game, or use `/gamerule`.
- Every number is in one commented file, `config/isotherm-balance.json5`.
- Heat is simulated near players only, within a time limit per tick, so that the game stays smooth.
- It has not been tested together with other temperature or thirst mods; running two at once is not recommended.

## How it was made

The code, textures, icon and texts of this mod were created with generative AI (Claude) at the direction of the author.
