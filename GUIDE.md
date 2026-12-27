# Isotherm: player's guide

Every block in the world, air included, has a temperature. Heat creeps through metal, rises through air, gathers under
ceilings and leaks out of holes in the roof. It can freeze you, burn you, parch you, or carry you into the sky.

All pictures were taken in the game with this mod, in a flat test world.

## Installing

You need **Minecraft Java 26.4** and Java 25 (the Minecraft launcher brings its own).

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer for Minecraft 26.4.
2. Put these two files into the `mods` folder of your Minecraft folder:
   - `isotherm-1.0.0.jar` (from this project's `build/libs` folder)
   - [Fabric API](https://modrinth.com/mod/fabric-api) for 26.4
3. Start the game with the Fabric profile.

On a dedicated server, put both files into the server's `mods` folder. Every player needs them too.

## First steps

- Press **H** for the settings and **J** to show or hide temperatures. Both keys can be changed under *Options → Controls*.
- A new world starts in early spring, so it is a little cooler than the biome table below says.
- The blue drops above your food are your **thirst**. Carry water.
- Snowy biomes are deadly without warm clothes or a fire.

## How heat behaves

![A campfire in a closed room with temperatures shown](docs/images/room.png)
*A campfire 24 seconds after lighting. The air right above it is hottest, it spreads out under the ceiling, and the floor is still at 18 to 21°.*

- **Hot air rises, cold air sinks.** A fire warms the ceiling first. A hole in the roof lets the warmth out. Closed doors,
  glass panes and walls stop air; open doors, fences and torches do not.
- **Materials differ.** Copper, gold and diamond blocks carry heat best, then iron. Stone and glass are middling. Wood is
  poor, and wool is best at keeping heat in: in our tests a wool room ended up about twice as far above the outside
  temperature as the same room in stone.
- **Things take time.** Heavy blocks warm slowly and stay warm after the fire is out.

| Heat source | °C | | Cold source | °C |
|---|--:|---|---|--:|
| Lava | 1100 | | Snow | −1 |
| Fire / soul fire | 700 / 550 | | Ice | −4 |
| Campfire / soul campfire | 600 / 450 | | Powder snow | −8 |
| Lit furnace, smoker, blast furnace | 260 | | Packed ice | −12 |
| Magma block | 240 | | Blue ice, ice crystal | −25 |

Torches, lanterns and candles give a little warmth. Cold sources never warm anything: where it is colder than they are,
they are simply as cold as the place.

### Heat pipes

![Copper blocks leading away from lava](docs/images/chain.png)
*Twelve copper blocks touching lava on the left: 443°, 323°, 236° and so on, cooler with every block.*

A row of copper blocks carries heat. It weakens along the way, so a pipe is useful for roughly six to eight blocks.

![A hut in a frozen biome with a copper pipe inside](docs/images/heat_pipe.png)
*A wooden hut in the frozen peaks. The copper row along the back wall leads outside to a single block of lava. After five minutes the thermometer shows 60 °C while it is −22 °C outside.*

![The outer end of the pipe with temperatures shown](docs/images/heat_pipe_overlay.png)
*The outer end of the same pipe, with the lava set in stone.*

That hut is far too hot, by the way. Use a longer pipe, or leave a hole in the roof.

**Careful:** as in the unmodded game, open lava can set nearby wood on fire. Build with stone around it, or cover the lava.

### Glowing rock and metal

![A glowing copper chain at night](docs/images/glow_chain.png)
*At night: the copper next to the lava (hidden inside the obsidian) glows orange at 426°, the next blocks a duller red. Obsidian and stone stairs glow too.*

Rock and metal start to glow a faint dull red at 170 °C and turn brighter and more orange up to 900 °C. If it glows, do not
step on it. The glow fades as the block cools:

![Fresh obsidian glowing bright orange](docs/images/glow_fresh_obsidian.png)
*Obsidian that was lava a moment ago, front right.*

![The same obsidian glowing dull red](docs/images/glow_fading.png)
*The same blocks about 16 seconds later. Half a minute after the start they are dark.*

The glow is visible in the dark but does not light up its surroundings.

### Sand becomes glass

![Sand around lava](docs/images/sand_before.png)
*Before: a lava pool on the left, and lava with a copper bar on the right.*

![Glass around lava](docs/images/sand_after.png)
*After five minutes: the sand touching the lava has become glass, and so has the sand along the hottest part of the copper.*

Sand and red sand turn into glass after about a minute above 180 °C, sooner if they are much hotter. In our test this took
65 seconds beside lava and 80 seconds beside the hot copper. A campfire on top is not enough. If the sand cools down, it
slowly loses its progress. It also starts over if you leave the world.

### Ice and snow thaw

![Snow around a campfire](docs/images/thaw_before.png)
*Snow in a snowy plain, a few seconds after lighting a campfire.*

![The same place later](docs/images/thaw_after.png)
*Later: a bare patch around the fire. The rest of the snow and the ice in the back stay.*

Snow, powder snow and ice thaw where it is warmer than about 3 °C, faster the warmer it is. Snow disappears layer by layer, and
ice turns into water. Packed and blue ice only thaw next to something really hot (above 90 °C), so ice roads are safe.

- **In warm biomes** snow and ice that you place thaw by themselves within a few minutes. Snow houses on the plains do not last!
- **In snowy biomes** natural snow and ice stay all year, even in summer. Only a heat source thaws them, and new snow does not
  settle where it is kept warm.
- You can switch this off with **Melting** in the settings.

## You and the climate

### Cold

![A frozen player's view](docs/images/freezing.png)
*Frozen solid on the frozen peaks at night: frosty screen, blue hearts and slow steps, as in powder snow.*

You start to freeze when it *feels* below 0 °C. First you get slower; once frozen solid you lose half a heart every two
seconds. At −10 °C that point comes after 90 seconds, and the colder it is, the sooner. On the frozen peaks at night an
unprotected player died after 70 to 75 seconds.

- **Clothes** keep out some cold. Each piece of leather makes it feel 6° warmer (24° for a full set), netherite 3°, iron,
  diamond and turtle shell 2°, copper and gold 1.5°, chainmail 1°.
- **Being wet** feels 10° colder, and standing under the open sky 3° colder.
- **A roof, walls and a fire** beat everything. As in the unmodded game, leather also protects you from powder snow, but not
  from a cold climate.

![Inside a hut with a campfire](docs/images/shelter.png)
*The same frozen night in a small wooden hut with a campfire: 12 °C and full health.*

### Hot blocks

Standing on a hot block hurts, no matter how it got hot. Metal burns from about 55 °C. Stone, sand and wood pass on less of
their heat, so they must be hotter to hurt. Any boots help a little, leather boots more and linen sandals most. Fire Resistance protects you fully.

### Thirst

![The thirst bar](docs/images/thirst_bar.png)
*Five of 20 thirst points left, shown as two and a half drops above the food bar.*

A full bar lasts about 25 minutes at rest in mild weather. Above 24 °C you dry out faster (almost three times as fast at
38 °C), and twice as fast again while sprinting.

- **Drink** water bottles and other potions (4 drops), milk (5), soups and stews (2 to 2½), honey (1½) or melon (1).
  Apples, berries and ice balls give half a drop.
- **From the world:** sneak and use an empty hand on water or a water cauldron (1 drop).
- **At 3 drops** you can no longer sprint. **At 1½ drops** you get slow and weak, and wounds stop healing. **At zero** you
  lose half a heart every 4 seconds. On Hard this can kill you.
- On Peaceful you do not get thirsty.

### Clothes for the heat

![A player in linen](docs/images/linen.png)
*A full set of linen in the desert.*

Each piece of linen makes hot places feel 5° cooler, down to a comfortable 24 °C. In the desert at 40 °C a full set cut thirst to
a third in our test. Linen sandals also have the best soles for hot floors: on copper at 73 °C they prevented all damage. Linen
gives little armor and no protection from cold.

![Crafting recipe](docs/images/recipe_linen.png)
*Two wheat and two string make two linen cloths.*

Craft hat, shirt, trousers and sandals from linen cloth in the usual armor shapes (5, 8, 7 and 4 cloths). Cloth also repairs them.

### Flying on warm air

![Gliding over a lava lake](docs/images/thermal.png)
*Gliding with an elytra across a lava lake.*

Hot air lifts a glider. In our test a glider that would have sunk to 8 blocks above the ground was still at 17 blocks after
crossing a 25-block-wide lava lake. The lift is strongest low over the lava and fades out about 30 blocks up. Air that is
colder than its surroundings, for example close above ice in a warm biome, pushes you down.

## Animals and other mobs

![Chickens near a warm wall](docs/images/mobs_warm.png)
*Most chickens in this cold pen have gathered near the wall with lava behind it. In our test they spent about half their time in the quarter of the pen they find comfortable.*

- **Animals look for comfort.** When they are too cold they wander towards warmth, and when too hot towards somewhere cooler.
  Most like 4 to 32 °C. Polar bears, goats, foxes, wolves and sheep like it colder; camels, armadillos, parrots and striders warmer.
- **Hot floors** hurt mobs that stay on them. Mobs walk around them if they can and run off if they feel the heat. Villagers and
  iron and copper golems are spared.
- **Snow golems** melt where it is warmer than 32 °C.
- The cold never harms mobs.

## Climate

What a place is like before anything heats or cools it:

- **Day and night.** The first number in the table is the warmest time of day (early afternoon), the second the coldest (the
  small hours).
- **Borders.** Neighbouring biomes blend into each other over about 36 blocks. Narrow biomes, such as rivers, therefore take on
  some of their neighbours' temperature.
- **Height.** Above y = 90 it gets 0.8° colder every 10 blocks, so mountains are colder than their number.
- **Rain** takes off 4°, a thunderstorm 6°.
- **Underground**, from 8 to 24 blocks below the surface, all this fades. Ordinary caves are around 12 °C, a little warmer
  under hot biomes and cooler under cold ones, and below y = 0 it gets 3° warmer every 10 blocks.

### Seasons

Spring, summer, autumn and winter follow each other. The temperature shifts a little every day. It is highest in the
middle of summer, lowest in the middle of winter, and matches the table in the middle of spring and autumn. The last column
of the table says how many degrees summer adds and winter takes away: 10 on the plains, but only 4 in the desert and 2 in the
jungle. Caves, the Nether and the End have no seasons.

A season lasts 8 in-game days unless you change that in the settings. Sleeping through the night counts. Seasons change only
the temperature: no snow falls and no leaves turn.

### All biomes

<!-- biomes -->
| Biome | Day °C | Night °C | Seasons ± |
|---|--:|--:|--:|
| Desert | 40 | 9 | 4 |
| Eroded badlands | 38.5 | 11 | 4.5 |
| Badlands | 37 | 13 | 4.5 |
| Wooded badlands | 33 | 13.5 | 5 |
| Savanna | 31 | 17 | 4 |
| Sparse jungle | 30 | 22.5 | 2.5 |
| Savanna plateau | 29.5 | 14 | 4.5 |
| Jungle | 29 | 24 | 2 |
| Windswept savanna | 28.5 | 12 | 5 |
| Bamboo jungle | 28 | 23 | 2 |
| Mangrove swamp | 27 | 22 | 4 |
| Warm ocean | 26 | 23.5 | 3 |
| Beach | 23 | 16 | 7 |
| Lukewarm ocean | 22.5 | 20 | 4 |
| Swamp | 22 | 16.5 | 6 |
| Deep lukewarm ocean | 21.5 | 19 | 4 |
| Sunflower plains | 21 | 12 | 10 |
| Flower forest | 19.5 | 12.5 | 9.5 |
| Plains | 19 | 10 | 10 |
| Forest | 18 | 11.5 | 9.5 |
| Dappled forest | 17.5 | 10 | 11 |
| Birch forest | 17 | 10.5 | 10 |
| Ocean | 16.8 | 14 | 5 |
| Mushroom fields | 16.5 | 13 | 4 |
| Old growth birch forest | 16 | 11 | 9.5 |
| Deep ocean | 15.8 | 13.2 | 5 |
| Cherry grove | 15.5 | 7.5 | 10 |
| Dark forest | 15 | 11.5 | 8 |
| River | 14.5 | 9.5 | 8 |
| Meadow | 14 | 5 | 10 |
| The void | 13 | 13 | 0 |
| Stony peaks | 12 | −1 | 9 |
| Stony shore | 11.5 | 6 | 8 |
| Pale garden | 11 | 7 | 8 |
| Old growth pine taiga | 10 | 4 | 11 |
| Taiga | 9 | 2 | 12 |
| Windswept forest | 8.5 | 1.5 | 10 |
| Old growth spruce taiga | 8 | 2.5 | 11 |
| Windswept hills | 7.5 | 1 | 10 |
| Windswept gravelly hills | 7 | −0.5 | 10 |
| Cold ocean | 6 | 3 | 5 |
| Deep cold ocean | 5 | 2.2 | 5 |
| Snowy beach | −2 | −7 | 9 |
| Frozen river | −4 | −10 | 10 |
| Snowy plains | −5 | −14 | 11 |
| Frozen ocean | −6 | −11 | 8 |
| Grove | −7 | −14 | 10 |
| Deep frozen ocean | −8 | −13 | 8 |
| Snowy taiga | −9 | −16 | 12 |
| Snowy slopes | −12 | −20 | 9 |
| Ice spikes | −14 | −23 | 9 |
| Jagged peaks | −18 | −27 | 8 |
| Frozen peaks | −22 | −30 | 8 |

| Cave, Nether and End biomes | Always °C |
|---|--:|
| Dripstone caves | 13.5 |
| Lush caves | 20.5 |
| Deep dark | 4.5 |
| Sulfur caves | 32 |
| Ice caves | −11 |
| Nether wastes | 42 |
| Crimson forest | 45 |
| Warped forest | 36 |
| Soul sand valley | 25 |
| Basalt deltas | 50 |
| The end | 8.2 |
| End highlands | 6.5 |
| End midlands | 7.2 |
| End barrens | 5.2 |
| Small end islands | 4 |
<!-- /biomes -->

Biomes added by other mods get a value based on their built-in temperature.

## Thermometers

![All three thermometers in a warm room](docs/images/thermometers.png)
*Mercury thermometer, digital thermometer and, in the hand, the infrared thermometer, all in the same warm room.*

![The same wall in the cold](docs/images/thermometers_cold.png)
*The same wall at about −13 °C. The mercury has dropped.*

### Mercury thermometer

![Crafting recipe](docs/images/recipe_mercury.png)
*Glass pane, cinnabar, stick, from top to bottom. Redstone works in place of cinnabar.*

Hang it on a wall. It shows the air temperature right there. The marks are 10° apart, and the one on the left is 0 °C. The scale
runs from −40 to 60 °C.

### Digital thermometer

![Crafting recipe](docs/images/recipe_digital.png)
*Iron nuggets above and below; redstone, glass pane and Nether quartz in the middle.*

The same, with an exact number, in °C or °F.

![Fahrenheit display](docs/images/thermometers_fahrenheit.png)
*Set to Fahrenheit.*

### Thermometers and redstone

![A digital thermometer switching a lamp](docs/images/thermostat.png)
*Set to 23 °C: it is 36 °C, so the lamp above is on.*

- **Thermostat.** Click a digital thermometer to set a temperature. The first click takes the present one. After that, clicking the
  upper half raises it by 1° and the lower half lowers it; sneak with an empty hand for steps of 10°. The set temperature appears
  below the reading. From that temperature up it gives a full redstone signal to its surroundings and to the wall it hangs on, like a
  button.
- **Comparators** read both wall thermometers, also through the wall they hang on: strength 1 from −25 °C and one more every 5°, up to
  15 at 45 °C.

### Infrared thermometer

![Crafting recipe](docs/images/recipe_infrared.png)
*Three copper ingots, an amethyst shard and redstone.*

![Pointing at lava](docs/images/infrared_lava.png)
*Pointed at lava.*

Hold it and look at a block up to 48 blocks away. The surface temperature appears next to the crosshair. It reads blocks and
fluids, but not air.

## Settings

![The settings menu](docs/images/settings.png)
*Press H to get here.*

![The button in the game menu](docs/images/pause.png)
*There is also a button at the bottom right of the game menu.*

**Display** settings are yours alone:

- **Block temperatures**: writes the temperature on every nearby block and into the air. White is mild, blue cold, red hot.
  Blocks that are completely buried show theirs once you uncover a side.
- **Distance**: how far around you, from 2 to 8 blocks.
- **Unit**: °C or °F.

**World rules** apply to everyone. In singleplayer you can change them; on a server only operators can.

- **Thirst**, **Temperature damage** (freezing and hot blocks) and **Thermals** (lift for gliders)
- **Melting**: ice and snow thaw, hot sand becomes glass.
- **Seasons**: on or off. The calendar stands still while they are off.
- **Season length**: 1 to 90 days. Your place in the current season is kept when you change it.
- The line below shows the current season.

The same rules exist as commands, for example `/gamerule isotherm:season_length 12` (up to 1000 days).

### Changing the numbers

Every temperature, material and damage value is in one text file with explanations: `config/isotherm-balance.json5`, created
the first time you open a world. Edit it and run `/reload`. Delete it to get the original values back. On a server, the
server's file counts.

## Things to try

1. **Watch heat rise.** Build a closed room, press J, light a campfire and look up.
2. **Heat a hut in the snow** with a copper pipe from a lava pit outside.
3. **Compare walls.** Build the same room in stone and in wool, with a campfire in each and a digital thermometer on the wall.
4. **Make glass** without a furnace: dig a small pit in a beach, pour in lava and wait a minute.
5. **Let the house heat itself.** Hang a digital thermometer on the wall, set it, and use its signal to drive a piston that
   opens a hole in the roof when it gets too warm.
6. **Put out lava** with water at night and watch the obsidian glow and fade.
7. **Catch a thermal.** Glide low across a lava lake, then climb out at the far side.

## Good to know

- Heat is only calculated within about 4 chunks of a player. Elsewhere it stands still until someone comes back, like a
  furnace in an unloaded chunk. Temperatures are saved with the world.
- In places with a great deal of lava, such as the Nether, heat may spread more slowly than usual. This keeps the game smooth.
- After a biome is changed with `/fillbiome`, the climate follows within a few seconds.
