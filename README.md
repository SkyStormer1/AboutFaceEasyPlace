<div align="center">

<img src="src/main/resources/assets/aboutfaceeasyplace/icon.png" width="128" alt="About Face Easy Place icon">

# About Face Easy Place

### *A Litematica Plugin*

**Litematica's Easy Place, with every block facing the right way on a vanilla server.**

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2%20%7C%2026.3%20%7C%2026.4-62B47A?style=for-the-badge&logo=minecraft&logoColor=white)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Loader-Fabric-DBD0B4?style=for-the-badge&logo=fabric&logoColor=333)](https://fabricmc.net/)
[![Litematica](https://img.shields.io/badge/Requires-Litematica-9B59B6?style=for-the-badge)](https://github.com/sakura-ryoko/litematica)
[![Client only](https://img.shields.io/badge/Client--side-No%20server%20mod-4A90D9?style=for-the-badge)](#installing)
[![Licence](https://img.shields.io/badge/Licence-MIT-555?style=for-the-badge)](LICENSE)

</div>

---

> Build from a schematic on any normal server and every stair comes out facing whichever way you
> happened to be standing. Pistons point at you. Hoppers feed the wrong way. Repeaters sit on one
> tick, comparators never subtract, and every door is shut.
>
> **This fixes that.** Nothing is needed server-side.

<div align="center">

| | Stairs & furnaces | Pistons & observers | Hoppers & logs | Repeaters & comparators | Doors, gates, trapdoors |
|:--|:--:|:--:|:--:|:--:|:--:|
| **Easy Place alone** | ❌ facing | ❌ facing | ❌ facing | ❌ delay / mode | ❌ always shut |
| **With this** | ✅ | ✅ | ✅ | ✅ | ✅ |

</div>

> [!WARNING]
> **This may trigger anti-cheat.** To get a block placed the right way round, the mod tells the
> server you are looking somewhere you are not — for the moment of the placement, and for a piston,
> observer or the like already while you look at where it goes — and makes the clicks that set a
> repeater or open a door straight after placing it. Every packet is one a player
> could send, and a plain vanilla server accepts all of them, but a server running an anti-cheat
> plugin may see snap rotations or fast clicks and flag, kick or ban you. **Check a server's rules
> before using it there.**

---

## What it does

Easy Place on a server without Carpet or Servux has no way to tell the server which way round a
block goes, so the server decides for itself from where you are looking and which face you
clicked. This mod works out the look and the click that make vanilla's *own* rules produce the
block the schematic asks for, claims them for that one placement, and puts everything back. Your
camera never moves.

- **Facing, axis, half, hinge, rotation** — stairs, slabs, logs, hoppers, furnaces, chests, doors,
  trapdoors, fence gates, signs, banners, skulls, lanterns, end rods, lightning rods, rails.
- **Pistons, observers, dispensers, droppers, crafters and barrels.** These read where your *head*
  is pointing, which a vanilla server only updates once a tick. The mod turns it ahead of time for
  the block under your crosshair, so they go down as fast as anything else.
- **Settings that only exist after placing** — repeater delay, comparator mode, a lone redstone dot,
  note block pitch, daylight detector inversion, levers, and open doors, trapdoors and fence gates.
  The mod uses the block the right number of times as soon as it is down.
- **Hanging signs**, hanging from a ceiling or mounted on a wall, including the chained style.
- **Candles, sea pickles, turtle eggs, petals, leaf litter and snow layers** are added to, one at a
  time while you hold Easy Place, until there are as many as the schematic has.
- **Double slabs** go down as two halves, and a finished slab, candle or snow layer is never added to
  by a stray click.
- **Vines and glow lichen** only go on a side the schematic has them on.
- **Spigot and Paper servers.** These drop clicks that arrive too close together, so the uses a
  note block needs go out a few at a time, each batch once the server has answered the last.
- **No containers opened by accident.** A click that would open a dropper or chest underneath a
  small schematic block places the block instead, and holding the key does not undo a door or
  repeater that has just been set.
- **Block substitutes** — let other blocks be built in place of a schematic's (any glass for glass, deepslate
  for stone) and still pass the verifier. See [Block substitutes](#block-substitutes).

Candidates are tried by asking the block itself what it would place — the same question the server
answers — so anything that cannot be made right is **skipped rather than placed wrongly**, and
Litematica comes back to it. That includes a button, lantern, sign or torch whose wall, ceiling or
floor is not built yet: it waits for it rather than going on some other surface.

<details>
<summary><b>Limits</b> — things a vanilla server does not allow</summary>

<br>

- **A lone curved or sloped rail.** Vanilla only curves or slopes a rail towards real neighbouring
  rails. In a connected track they form as the track goes down; an isolated one cannot be made.
- **A skull on a wall that is not there.** Vanilla refuses to place a wall skull without a solid
  block behind it, even though it survives the wall being removed later.
- **A door's hinge next to another door.** The doors beside it decide it. If one is skipped with
  *"the door beside it decides its hinge"*, place that door before its neighbour.
- **A copper golem statue's pose.** It is placed facing the right way, but its pose is left for you.
- **Powered state.** Whether something is powered comes from the circuit, not the placement.
- **Note blocks are slow on Spigot and Paper.** Those servers throw away clicks that arrive too
  close together, and a high note takes up to 24 of them. So they go out three at a time, waiting
  for the server to answer each batch before the next — a note block can take a second or more to
  reach its pitch, longer with a high ping. Vanilla servers and single player have no such limit.

</details>

---

## Installing

There is a jar for each Minecraft version. Download the one for yours from the
[releases page](https://github.com/SkyStormer1/AboutFaceEasyPlace/releases) and drop it into
`.minecraft/mods` alongside:

| | 26.2 | 26.3 | 26.4 and 26.4.1 |
|:--|:--:|:--:|:--:|
| [Fabric Loader](https://fabricmc.net/use/) | 0.19.3+ | 0.19.5+ | 0.20.1+ |
| [Fabric API](https://modrinth.com/mod/fabric-api) | for 26.2 | for 26.3 | for your version |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | 1.13.12+ | 1.14.1+ | 1.14.1+ |
| **[Litematica](https://github.com/sakura-ryoko/litematica)** + **MaLiLib** (required) | **0.28.0+** | **0.29.0+** | **0.30.0+** (0.30.2+ on 26.4.1) |
| [Mod Menu](https://modrinth.com/mod/modmenu) (optional, for the settings screen) | for 26.2 | for 26.3 | for your version |

The Litematica versions are Litematica's own; use the MaLiLib release that goes with it.

In Litematica's settings, leave `easyPlaceProtocolVersion` on **Auto**. That is how Litematica tells
a vanilla server from a Carpet or Servux one, and this mod stays out of the way on the latter.

> [!TIP]
> **Tweakeroo users:** turn **Accurate Block Placement** off while Easy Placing. It sends its own
> rotation with every placement, which on a vanilla server fights this mod's. The mod warns you
> once if it notices.

## Using it

There is nothing to switch on. The mod is active exactly when Easy Place is, and only ever touches
blocks the schematic asks for.

It works the same in **single player** as on a vanilla server. On servers running Carpet or Servux,
Litematica's own protocol carries orientation, so the mod steps back — except for what that protocol
misses: it still sets repeaters, comparators, dust dots, doors and the like once they are down.

Settings are behind Mod Menu's cog, or in `config/aboutfaceeasyplace.json`:

| Setting | Default | |
|:--|:--:|:--|
| **Align Easy Place orientation** | on | The master switch, also for block substitutes and stripping. Also on a keybind (unbound by default) under *Controls*. |
| **Skip blocks that cannot be aligned** | on | Off places them anyway, facing however they come out. |
| **Show action bar messages** | on | The occasional note about a skipped block. |
| **Log every placement** | off | One log line per steered placement, and a warning if the server disagreed with it. Worth turning on before reporting a problem. |
| **Strip wood with your axe** | on | Where the schematic has stripped wood or logs and you have none, but do have the unstripped block and an axe, places that and strips it. Stripped blocks you already have are used first, and an axe with one use left is never used. |

> [!TIP]
> **Litematica → Generic → `placementRestriction`.** Holding right-click repeats the click, and
> Litematica lets those repeats place your held block where the schematic has nothing. Turn this on
> to stop stray end rods, banners and the like turning up off the build.

### Block substitutes

For redstone, or a schematic that is only there for its shape, you can let other blocks be built in
place of the schematic's: **Block substitutes…** in the settings.

- **Profiles** — make your own ("All glass", "Stone"), rename and delete them. An "All glass" one
  is there to start with.
- **Groups** — a profile is a list of groups, picked in a block grid: every block in a group is a
  substitute for every other. Friends of friends count: put a block that is already in another
  group into a new one and the two join. Click and drag across the grid to pick many at once.
- **Per placement** — in Litematica's own settings for a placement (Schematic Placements →
  Configure), **Substitutes** at the top right switches them on (off until you do), and **…** picks
  which profiles that placement uses. The same is on the Block substitutes screen for every
  placement loaded, and the switch on a keybind (unbound by default). A placement is known by its
  schematic's file and its own name: give two of the same schematic different names to switch
  them apart.

Where substitutes are on, a substitute counts as the right block: the schematic verifier calls it
correct, the overlay shows nothing to do, and Easy Place leaves it alone. Where nothing is placed
yet, Easy Place puts down the block in your hand if it is the schematic's or a substitute, then the
schematic's block if you have it, then the first substitute you have. A substitute keeps the block's
facing and type, and only counts where it is the same shape: a stair for a stair, a slab for a slab.
Litematica's material list still lists the schematic's blocks.

## Building

Requires **JDK 25** or newer.

```bash
./gradlew build          # a jar for every Minecraft version
./gradlew :26.4:build    # just the one for 26.4 and 26.4.1
```

Each jar lands in `versions/<minecraft version>/build/libs/`. There is one source tree for all of
them, built with [Stonecutter](https://stonecutter.kikugie.dev/): lines that differ between versions
are marked with `//?` comments, and each version's dependencies are in
`versions/<minecraft version>/gradle.properties`.

Litematica and MaLiLib are fetched at build time, for compiling only; they are not bundled in the
jar.

---

## Licence and origin

**MIT** — see [LICENSE](LICENSE).

Written from scratch; contains no code from Litematica, Tweakeroo, any printer mod or any other
project. Their source was read only to learn how they behave, so this mod can work alongside them.

A companion to [**About Face**](https://github.com/SkyStormer1/AboutFace), and built on the same
idea: present the server with the inputs that produce the answer you want, rather than argue with
the answer it gives. Claiming a rotation and choosing a click are long-standing, widely used
client-side techniques, not inventions of any one mod.

Litematica is by [masa](https://github.com/maruohon), maintained for modern versions by
[Sakura-Ryoko](https://github.com/sakura-ryoko). This mod is a plugin for their work, not a
replacement for it.
