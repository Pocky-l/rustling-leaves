<p align="center">
  <img src="docs/showcase/title.gif" alt="Rustling Leaves" width="834">
</p>

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves"><img alt="CurseForge downloads" src="https://img.shields.io/curseforge/dt/1729578?logo=curseforge&label=CurseForge&color=F16436"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves/files"><img alt="Minecraft 1.20.1, 1.21.1, 1.21.11, 26.1.2, 26.2, 26.3, 26.4.1" src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%201.21.11%20%7C%2026.1.2%20%7C%2026.2%20%7C%2026.3%20%7C%2026.4.1-62B47A"></a>
  <a href="https://neoforged.net"><img alt="NeoForge, Forge or Fabric" src="https://img.shields.io/badge/Loader-NeoForge%20%7C%20Forge%20%7C%20Fabric-F16436"></a>
  <img alt="Client-side" src="https://img.shields.io/badge/Client--side-any%20server-d98a3a">
  <a href="LICENSE"><img alt="License MIT" src="https://img.shields.io/badge/License-MIT-blue"></a>
</p>

<p align="center"><i>Leaves fall from the trees, lie on the ground and blow around in the wind.</i></p>

<p align="center"><b>Every tree drops its own leaves: oaks and birches go yellow and red, spruces shed needles, cherries drop petals. The leaves pile up on the ground, float on water and fly off with every gust. The mod only runs on your side, so it works on any server.</b></p>

<p align="center"><img src="docs/showcase/forest.gif" alt="Autumn leaves falling in a forest, a gust blowing through" width="720"></p>

<p align="center"><b>Thousands</b> of leaves at once &middot; <b>Every tree</b>, modded ones too &middot; <b>No blocks or items</b>, nothing to install on the server</p>

## Features

<h3 align="center">On the water</h3>
<p align="center"><img src="docs/showcase/lake.gif" alt="Leaves blowing off the trees and settling on a lake" width="720"></p>
<p align="center"><i>Leaves that land on a lake stay afloat and drift with the current. They gather into little rafts by the shore,<br>soak through and slowly sink.</i></p>

<h3 align="center">Under the spruces</h3>
<p align="center"><img src="docs/showcase/taiga.gif" alt="Needles falling in a spruce forest" width="720"></p>
<p align="center"><i>Conifers shed needles instead of leaves, and much less often. Under old spruces the ground is rusty with them.</i></p>

<h3 align="center">Cherry blossom</h3>
<p align="center"><img src="docs/showcase/cherry.gif" alt="Cherry petals drifting through a cherry grove" width="720"></p>
<p align="center"><i>Cherry trees drop petals, and a gust carries them through the whole grove.<br>With Serene Seasons the blossom falls in spring and the leaves in autumn.</i></p>

<h3 align="center">Piles, rakes and wind</h3>
<p align="center"><i>Walk through a pile and the leaves scatter, jump into one and they fly up. Sneak with a hoe or a shovel to rake them into a heap.<br>Squalls strip the trees, whirlwinds wander over open ground, and a wind charge blows the leaves away in a ring.</i></p>

More in detail:

- Leaves let go of the crowns and come down like real ones: fluttering, gliding in pendulum swings or tumbling. They
  wear the falling leaf textures of newer Minecraft versions (the mod's classic shapes are one config switch away) and
  cast crisp pixel shadows that follow the sun.
- The forest floor has patchy litter, drifts against trunks and walls and piles that slump to a natural slope and rot
  away slowly. It is saved with the world.
- Steps push leaves aside and leave a trail, mobs and arrows stir them, sneaking leaves a carpet untouched. Every step
  rustles with real field recordings: dry crunch, soggy wet leaves, the scrape of a rake.
- Leaves take the colour of their tree in every biome, modded trees included, with a share of autumn colours.
- Every tree can be set up on its own in game: its leaf texture (vanilla leaf, petal, needles, maple, oak, ginkgo,
  willow or a resource pack's), its own colours, how many turn, how often it sheds, how heavy its leaves are, how well
  they glide, their size and how long they lie. Or switch the leaves of one tree off entirely.
- Cached GPU meshes and a simplified far layer keep thousands of leaves cheap out to the render distance.

## Controls

No keys. Just play:

| Action | Effect on leaves |
|---|---|
| Walk / sprint through leaves | Pushes them aside and leaves a trench; a few fly up |
| Sneak | Walk over a thin carpet without disturbing it |
| Jump into a pile | Leaves splash up around you |
| Sneak + hold right click with a hoe or shovel | Rake the leaves around that spot into a pile |
| Throw a wind charge | Blows leaves away in a swirl |
| Explode TNT | Clears the ground and throws leaves high into the air |
| Hit or mine a leaves block | Shakes leaves loose with every blow |
| Break a leaves block | Releases a burst of leaves |
| Flint and steel / fire charge on leaf litter | The leaves around (about 2 blocks) burn at once |

## Configuration

`/rustlingleaves fallrate <value>` (client command, works on any server) sets `leaves.fallRate` in game, e.g. `3` for a
thick leaf fall; without a value it shows the current one.

### Trees

Mods -> Rustling Leaves -> Config -> **Trees**, or `/rustlingleaves trees` (looking at a tree opens that tree): every
leaves block, and "every tree" on top, with a little window of its leaves falling as they would. The game keeps running
behind the screen, so the trees around you show each change.

| Setting | What it does |
|---|---|
| Leaves | Off: this mod leaves the tree alone (no falling leaves, carpet or burst) |
| Carpet | A natural leaf carpet on new ground under the tree |
| Texture | By tree, leaf, petal, needles, maple, oak, ginkgo, willow or the old textures |
| Shedding | How often the tree drops leaves (1 like an oak, 1.5 birch, 0.15 spruce) |
| Weight | Heavier leaves fall faster and drift less |
| Glide | How much leaves sway and glide (0 drops them straight) |
| Size | Leaf size |
| Lies | In-game days until the fallen leaves rot (0 = until something moves them) |
| Autumn | Share of leaves in autumn colours (dead needles for conifers) |
| Autumn colours | The colours they turn to, e.g. `#C8552E, #E0A030` |
| Own colours | Colours instead of the tree colour; each leaf takes one, one colour makes them all alike |

The settings are saved in `config/rustling_leaves-trees.json`, which modpacks can ship: keys are a block id
(`minecraft:oak_leaves`), every tree of a mod (`biomesoplenty:*`), a block tag (`#minecraft:leaves`) or every tree
(`*`), all inside `"trees"`: `{"trees": {"minecraft:oak_leaves": {"texture": "maple", "colors": ["#C8352A"]}}}`. A
texture can also be a list of sprites from a resource pack (`"texture": ["mypack:block/leaf/a",
"mypack:block/leaf/b"]`, greyscale sprites are tinted). `/rustlingleaves trees reload` reads the file again.

### Options

`config/rustling_leaves-client.toml` (also in the in-game config screen: Mods -> Rustling Leaves -> Config):

| Option | Default | Description |
|---|---|---|
| `leaves.maxLeaves` | `8000` | Maximum number of moving leaves (0 disables the mod); lying leaves are not counted |
| `leaves.fallRate` | `1.0` | How often leaves fall from trees (0 = no falling leaves) |
| `leaves.treeFallRates` | `true` | Birches shed more, conifers less (off = all trees alike) |
| `leaves.placedLeaves` | `false` | Leaves placed by players (hedges, leaf roofs) shed and get litter like trees |
| `leaves.spawnRadius` | `32` | Radius around you in which trees drop leaves |
| `leaves.carpetDepth` | `4` | Natural leaf carpet thickness (leaves per quarter block, 0 = none) |
| `leaves.naturalPiles` | `true` | Drifts against walls and trunks and occasional piles in forests |
| `leaves.litterLifetime` | `10.0` | In-game days until a carpet of fallen leaves has rotted away (piles last longer, 0 = never) |
| `leaves.litterDistance` | `128` | How far lying leaves are shown (capped by the render distance) |
| `leaves.leafSize` | `1.0` | Size of the leaves |
| `leaves.shadows` | `true` | Pixel shadows under falling leaves, inside piles and around their foot |
| `leaves.oldLeafTextures` | `false` | Draw leaves with the mod's original textures (leaf shapes, needles, petals) instead of the falling leaves of newer Minecraft versions |
| `leaves.autumnColors` | `0.35` | Share of leaves in autumn colors |
| `leaves.immersiveWeatheringPiles` | `true` | Draw Immersive Weathering's leaf piles as leaf litter |
| `leaves.realisticWaves` | `true` | With Realistic Waves: floating leaves ride its waves (off = flat vanilla water level) |
| `leaves.livingWind` | `true` | With Living Wind, Petrichor or Hoarfrost: leaves blow with their wind (off = their own wind) |
| `leaves.fallingLeavesMod` | `false` | With Falling Leaves or Living Wind: keep their falling leaves as well (off = only Rustling Leaves' leaves fall) |
| `leaves.leavesPerBreak` | `14` | Leaves released by a broken or decayed leaves block |
| `physics.windStrength` | `1.0` | Wind strength (0 = still air) |
| `physics.windEvents` | `1.0` | How often squalls and whirlwinds happen (0 = never) |
| `physics.entityStrength` | `1.0` | How strongly players, mobs and projectiles push leaves |
| `physics.explosionStrength` | `1.0` | How strongly explosions and wind charges blow leaves |
| `physics.raking` | `true` | Rake leaves with a hoe or shovel while sneaking |
| `seasons.enabled` | `true` | With Serene Seasons: leaves fall in autumn, the litter rots before winter |
| `seasons.autumnFallRate` | `3.0` | Fall rate multiplier at the autumn peak (mid and late autumn; less in early autumn) |
| `seasons.winterFallRate` | `0.0` | Fall rate multiplier in mid and late winter (0 = no leaves fall) |
| `seasons.springSummerFallRate` | `0.02` | Fall rate multiplier in spring and summer (cherry blossom petals not affected) |
| `seasons.autumnColors` | `3.0` | Multiplier of `leaves.autumnColors` in late autumn (capped at all leaves) |
| `seasons.seasonalDecay` | `1.0` | Extra rot of the litter in late autumn and winter, in carpets per sub-season (0 = none) |
| `sound.rustleVolume` | `0.6` | Volume of rustling |

Leaf litter is saved in `saves/<world>/rustling_leaves/` (singleplayer) or `rustling_leaves/servers/<address>/`
(multiplayer).

## Compatibility

[![Pocky Shaders](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/pocky-shaders.png)](https://www.curseforge.com/minecraft/shaders/pocky-shaders) ✅ **[Pocky Shaders](https://www.curseforge.com/minecraft/shaders/pocky-shaders)** (shader pack) - a shader pack that sways grass and tree crowns with the same gust waves that blow the leaves.

[![Iris](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/iris.png)](https://modrinth.com/mod/iris) ✅ **[Iris](https://modrinth.com/mod/iris)** (shader packs) - leaves and litter are lit and shaded like the blocks around them, falling leaves glow against the sun like the tree crowns, floating leaves stay on top of the pack's water.

[![Oculus](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/oculus.png)](https://www.curseforge.com/minecraft/mc-mods/oculus) ✅ **[Oculus](https://www.curseforge.com/minecraft/mc-mods/oculus)** (shader packs on Forge) - the same as with Iris.

[![Sodium](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/sodium.png)](https://modrinth.com/mod/sodium) ✅ **[Sodium](https://modrinth.com/mod/sodium)** - works.

[![Serene Seasons](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/serene-seasons.png)](https://www.curseforge.com/minecraft/mc-mods/serene-seasons) ✅ **[Serene Seasons](https://www.curseforge.com/minecraft/mc-mods/serene-seasons)** (optional) - leaf fall is an autumn event: more and more red and yellow leaves, bare ground again early in winter.

[![Immersive Weathering: Renewed](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/immersive-weathering.png)](https://modrinth.com/mod/immersive-weather-renewed) ✅ **[Immersive Weathering: Renewed](https://modrinth.com/mod/immersive-weather-renewed)** (optional) - its leaf piles are drawn as soft Rustling Leaves litter that merges with the forest floor.

[![Realistic Waves](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/realistic-waves.png)](https://www.curseforge.com/minecraft/mc-mods/realistic-waves) ✅ **[Realistic Waves](https://www.curseforge.com/minecraft/mc-mods/realistic-waves)** (optional) - leaves floating on the sea ride its swell and surf, rising, sinking and tilting with every wave.

[![Falling Leaves](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/falling-leaves.png)](https://www.curseforge.com/minecraft/mc-mods/falling-leaves-forge) ✅ **[Falling Leaves](https://www.curseforge.com/minecraft/mc-mods/falling-leaves-forge)** (NeoForge and Forge) - Rustling Leaves takes over its falling leaves, so trees do not shed twice (its snow from snowy leaves stays; a config option keeps both).

[![Living Wind](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/compat/living-wind.png)](https://www.curseforge.com/minecraft/mc-mods/living-wind) ✅ **[Living Wind](https://www.curseforge.com/minecraft/mc-mods/living-wind)** (optional) - leaves blow with its wind: the way its wind vanes point and as hard as it blows, calm on a clear day, wild in a storm. Rustling Leaves takes over the leaves it blows out of the crowns (its grass and dust stay).

[![Petrichor](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/more-mods/petrichor.png)](https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms) ✅ **[Petrichor: Rain & Storms](https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms)** (optional) - leaves blow the same way the rain slants.

[![Hoarfrost](https://raw.githubusercontent.com/Pocky-l/rustling-leaves/main/docs/more-mods/hoarfrost.png)](https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards) ✅ **[Hoarfrost: Snow & Blizzards](https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards)** (optional) - leaves blow the same way the snow drifts.

## Installation

1. Install [NeoForge](https://neoforged.net) 21.1.144 or newer for Minecraft 1.21.1 (or NeoForge for Minecraft
   1.21.11, 26.1.2, 26.2, 26.3 or 26.4.1; Forge 47 or [Fabric](https://fabricmc.net) for 1.20.1) and pick the file for your
   Minecraft version and loader. On Fabric the mod also needs [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api)
   and [Forge Config API Port](https://www.curseforge.com/minecraft/mc-mods/forge-config-api-port).
2. Put this mod into the `mods` folder of your client. The server does not need it; installed there as well, it
   shows every player's raking at the exact spot to the players nearby.

## Building

```sh
./gradlew build
```

The jar is written to `build/libs/`.

## Credits

- Author: **Pocky**.
- Falling leaf and petal textures: from newer Minecraft versions, adapted for tinting. Needle, maple, oak, ginkgo and
  willow sprites, pile textures and logo: original, made for this mod. Sounds: CC0 field recordings from
  [Freesound](https://freesound.org) by Shain_T, SpliceSound, Magdaadga, lolamadeus, nickmaysoundmusic, audioninja001,
  Ryding, Garuda1982 and Stefan21100190, cut for the mod. Title font: [Fraunces](https://fonts.google.com/specimen/Fraunces) (OFL).

<!-- more-mods:start -->
## More mods by Pocky

**🌦️ Weather & nature**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><img src="docs/more-mods/hoarfrost.png" width="48" alt="Hoarfrost: Snow & Blizzards"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><b>Hoarfrost: Snow & Blizzards</b></a> - seven kinds of snowfall, a living wind and soft snow on the land (<a href="https://github.com/Pocky-l/hoarfrost">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><img src="docs/more-mods/petrichor.png" width="48" alt="Petrichor: Rain & Storms"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><b>Petrichor: Rain & Storms</b></a> - realistic rain, puddles, drips and branching lightning (<a href="https://github.com/Pocky-l/petrichor">source</a>)</td>
  </tr>
</table>

**🎨 Graphics & performance**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><img src="docs/more-mods/dhturbo.png" width="48" alt="Turbo for Distant Horizons"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><b>Turbo for Distant Horizons</b></a> - Distant Horizons terrain generated several times faster (<a href="https://github.com/Pocky-l/dhturbo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><img src="docs/more-mods/pocky_shaders.png" width="48" alt="Pocky Shaders"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><b>Pocky Shaders</b></a> - a cosy, natural shader pack that shows the weather of these mods (<a href="https://github.com/Pocky-l/pocky-shaders">source</a>)</td>
  </tr>
</table>

**🎄 Decoration**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/deck-the-fir"><img src="docs/more-mods/deck_the_fir.png" width="48" alt="Deck the Fir"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/deck-the-fir"><b>Deck the Fir</b></a> - a Christmas tree to decorate by hand with any item, lights and garlands (<a href="https://github.com/Pocky-l/deck-the-fir">source</a>)</td>
  </tr>
</table>

**🔮 Magic**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><img src="docs/more-mods/hextale.png" width="48" alt="HexTale"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><b>HexTale</b></a> - hextech magic to research, distil and bind with runes, inspired by Arcane and Thaumcraft (<a href="https://github.com/Pocky-l/HexTale">source</a>)</td>
  </tr>
</table>

**⚡ Tech & energy**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><img src="docs/more-mods/mekanismadvancedgenerators.png" width="48" alt="Mekanism Advanced Generators"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><b>Mekanism Advanced Generators</b></a> - nine tiers of solar panels, big solar generators, cubes and cables for Mekanism (<a href="https://github.com/Pocky-l/Mekanism-MoreSolarPanels">source</a>)</td>
  </tr>
</table>

**🛠️ Server tools**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><img src="docs/more-mods/inventorybackups.png" width="48" alt="Inventory Backups"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><b>Inventory Backups</b></a> - inventory and ender chest backups with one-click restore for admins (<a href="https://github.com/Pocky-l/inventory-backups">source</a>)</td>
  </tr>
</table>

**🧩 Libraries & addons**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/diegesis"><img src="docs/more-mods/diegesis.png" width="48" alt="Diegesis"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/diegesis"><b>Diegesis</b></a> - a library for interfaces you work with right on the block, with no menu screen (<a href="https://github.com/Pocky-l/diegesis">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-cobblemon"><img src="docs/more-mods/handson_cobblemon.png" width="48" alt="Hands-On Cobblemon"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-cobblemon"><b>Hands-On Cobblemon</b></a> - hold the Pokedex, pet your Pokemon and work Cobblemon's machines with your own hands (<a href="https://github.com/Pocky-l/handson-cobblemon">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><img src="docs/more-mods/handson_delight.png" width="48" alt="Hands-On Delight"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><b>Hands-On Delight</b></a> - cook in Farmer's Delight with your own hands, right on its blocks (<a href="https://github.com/Pocky-l/handson-delight">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing"><img src="docs/more-mods/handson_fishing.png" width="48" alt="Hands-On Fishing"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing"><b>Hands-On Fishing</b></a> - build your fishing rod by hand and reel in live fish, alone or with other fishing mods (<a href="https://github.com/Pocky-l/handson-fishing">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><img src="docs/more-mods/handson_furniture.png" width="48" alt="Hands-On Furniture"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><b>Hands-On Furniture</b></a> - open MrCrayfish's fridges, cabinets and drawers by hand and put food anywhere on their shelves (<a href="https://github.com/Pocky-l/handson-furniture">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><img src="docs/more-mods/handson_letsdo.png" width="48" alt="Hands-On Let's Do"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><b>Hands-On Let's Do</b></a> - work at the Let's Do stations with your own hands, right where they stand (<a href="https://github.com/Pocky-l/handson-letsdo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><img src="docs/more-mods/handson_vanilla.png" width="48" alt="Hands-On Vanilla"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><b>Hands-On Vanilla</b></a> - craft and smelt with your own hands, right on the crafting table and the furnace, client-side (<a href="https://github.com/Pocky-l/handson-vanilla">source</a>)</td>
  </tr>
</table>

<!-- more-mods:end -->

## License

[MIT](LICENSE)
