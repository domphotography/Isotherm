<context>
I want a Minecraft Java 26.4 mod that makes temperature a real, physical part of the
world. Every block, including air, has a temperature. The fun is in heat behaving
believably, so that I can predict it and use it: build a copper heat pipe, warm a
house, or catch a thermal over a lava lake. I want it detailed.

Use Fabric. 26.4 came out on 8 December 2026 and needs Java 25, so it is probably
newer than your training data. Check the current Fabric docs and the latest
Loader, Loom and Fabric API versions before writing code, and read the game's own
sources when an API doesn't behave as you expect.
</context>

<features>
Heat simulation
- Every block and air space has a temperature, starting from an ambient value set
  by biome, height, time of day, weather and depth underground.
- Materials differ in how well they conduct and store heat. Copper, iron and other
  metals carry it well; wool, wood and air carry it poorly.
- Heat sources and sinks include lava, fire, lit furnaces, lit campfires, ice and
  snow.
- Hot air rises and cold air sinks. Lighting a furnace or campfire in a room should
  warm the ceiling first, and walls and openings should affect where the air goes.

Effects on the player
- Getting too cold slows and then damages you, and you can freeze to death. Armor
  and shelter should matter. Fit this with vanilla powder snow freezing.
- Walking on a hot block hurts, including blocks heated indirectly, such as copper
  touching lava or at the end of a chain of copper blocks. Heat should weaken along
  the chain.
- A thirst meter that drains faster in hot conditions, with ways to drink and
  consequences for dehydration.
- While gliding with an elytra, rising hot air (for example over lava) lifts you,
  and sinking cold air pushes you down.

Thermometers (craftable items)
- Mercury thermometer: hangs on a wall and shows the air temperature there, with a
  column that visibly rises and falls.
- Digital thermometer: the same, with a numeric readout.
- Infrared thermometer: held, pointed at a block to read its surface temperature.
  It reads solid blocks and fluids, not air.

Settings menu
- An in-game menu with a toggle that shows the temperature of every nearby block,
  air included.
- Also offer °C or °F, and switches for thirst, temperature damage and thermals.
</features>

<engineering>
The game has to stay smooth, so don't simulate the whole world every tick. Design
something that only does detailed work where temperatures are changing or a player
is near, and still gives any block a sensible temperature when asked. Temperatures
that differ from ambient should survive saving and reloading. The server owns the
simulation, so it works in singleplayer and on a dedicated server.

Keep the numbers (conductivity, heat capacity, damage thresholds and so on) in one
easy-to-edit place. Where realism and fun conflict, favor fun and tell me what you
simplified.
</engineering>

<verification>
A mod that compiles can still behave wrongly, so check it in the running game.
Write automated tests for the heat rules, and confirm these in game:
1. In a closed room with a lit campfire, the ceiling warms before the floor.
2. A copper chain touching lava burns you near the lava and less farther away.
3. You can freeze to death somewhere very cold, and survive with shelter and heat.
4. An elytra glide over lava gains lift.
5. All three thermometers agree with the settings overlay.
Also check the frame rate and tick time near a large lava lake.
</verification>

<documentation>
When the mod works, write GUIDE.md for a player who has never seen it: how to
install it, every feature, crafting recipes, the settings menu and a few things to
try. Illustrate it with real screenshots taken in game with this mod, saved in the
project and linked from the guide. Look at each screenshot to confirm it shows what
its caption says. If you can't capture one, say so in the guide instead of using a
mock-up.
</documentation>

<working_style>
Before you start, tell me in a sentence or two what you plan to do. While you work,
give me a short update when you start a major part, change your plan or launch
something slow. Make ordinary design decisions yourself and list them at the end.
Keep progress notes and use git, so the work can be resumed. Finish all the
features above; suggest extras at the end instead of adding them. In your final
report, separate what you tested in game from what you couldn't.
</working_style>