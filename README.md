<div align="center">

# Attack on Titans

**A turn-based lane-defense strategy game in Java and JavaFX.**
Hold your walls against waves of titans by placing the right weapon on the right wall at the right time.

[![Build](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml/badge.svg)](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml)
![Java 17](https://img.shields.io/badge/Java-17-C8A24A)
![JavaFX 21](https://img.shields.io/badge/JavaFX-21-6E8A5A)
![Tests](https://img.shields.io/badge/engine%20tests-709%20passing-6E8A5A)

![The battlefield in the late game, with cannons firing on approaching titans](docs/screenshots/battle-hard-firing.jpg)

</div>

## About

Titans walk in from the right along several lanes, each guarded by a wall. Every turn you either buy a
weapon for one wall or let the turn pass; weapons fire on their own, titans advance, and the ones that reach
a wall start tearing it down. The battle escalates through three phases until the last wall falls. The goal
is to survive as long as possible and score as high as possible.

The project started as a university Java course project at the German University in Cairo. The game engine
follows the course specification and still passes all 709 of its tests. This version replaces the original
prototype interface with a full presentation layer in the style of an early-2000s strategy game: 3D-modelled
titans, walls and weapons pre-rendered into sprites, photo-textured landscapes, a synthesized soundtrack, and
a fixed, much faster AI player.

<table>
<tr>
<td width="50%"><img src="docs/screenshots/menu.jpg" alt="Title screen: a stone wall at dusk with the name carved into it"></td>
<td width="50%"><img src="docs/screenshots/battle-easy-firing.jpg" alt="Easy mode: three walls, cannons firing at the first titans"></td>
</tr>
<tr>
<td width="50%"><img src="docs/screenshots/help.jpg" alt="How to play panel"></td>
<td width="50%"><img src="docs/screenshots/game-over.jpg" alt="Game over summary with score, turns survived and titans killed"></td>
</tr>
</table>

## Features

- **Two difficulties:** 3 walls with 750 starting resources, or 5 walls with 625.
- **Four titan types:** pure, abnormal (fast), armored (takes reduced damage) and colossal (huge health, gains
  speed every turn).
- **Four weapons:** a piercing cannon that hits the 5 closest titans, a sniper cannon for the closest one, a
  volley cannon that covers 20 to 50 m, and a trap for titans at the wall.
- **Escalating phases:** Early, Intense and Grumbling. The sky reddens and the music intensifies as the battle
  goes on.
- **Animated turns:** every turn is replayed as movement, gunfire, hits, kills, wall damage and breaches.
- **AI player:** press <kbd>A</kbd> and the built-in AI plays the move it rates best.
- **Pre-rendered 3D art:** titans, walls and weapons are modelled, textured and lit in Blender, then rendered
  to sprite sheets the way classic RTS games did it. Walls show damage in stages and crumble when breached.
- **Original audio:** every sound effect and music cue is synthesized in code at start-up.

## Play it

You need **JDK 17 or newer** and **Maven 3.9+**. JavaFX is downloaded by Maven.

```bash
git clone https://github.com/abdelrahmananbar/AttackOnTitans.git
cd AttackOnTitans
mvn javafx:run
```

To build a standalone jar for your platform, run `mvn package` and then `java -jar target/attack-on-titans.jar`.
Each CI run also publishes ready-made jars for Windows, macOS and Linux under
[Actions](https://github.com/abdelrahmananbar/AttackOnTitans/actions).

### Controls

| Key | Action |
| --- | --- |
| <kbd>1</kbd> to <kbd>5</kbd>, or click a lane | Choose the wall to buy for |
| <kbd>Q</kbd> <kbd>W</kbd> <kbd>E</kbd> <kbd>R</kbd> | Buy a piercing cannon, sniper cannon, volley cannon or wall trap |
| <kbd>Space</kbd> | End the turn |
| <kbd>A</kbd> | Let the AI play one turn |
| <kbd>H</kbd> | How to play |
| <kbd>M</kbd> | Sound on or off |
| <kbd>Esc</kbd> | Back to the menu |

## How it is built

```
src/main/java/game
├── engine/              Game rules (model): battle, lanes, walls, titans, weapons, CSV data loading
│   └── ai/BattleAI      Lookahead AI player
└── gui/                 JavaFX presentation (view and controller)
    ├── GameApp          Window, screen changes, keyboard routing
    ├── MenuView         Animated title screen
    ├── BattleView       HUD, weapon shop, turn flow, overlays
    ├── Battlefield      Canvas renderer and turn playback with particles and projectiles
    ├── TurnReport       Diffs the battle before and after a turn to know what to animate
    ├── Assets           Loads sprite sheets and metadata, prepares hit-flash silhouettes
    └── audio/           Software mixer, synthesizer, sound effects and music
src/main/resources/game/gui/assets   Rendered sprites and backgrounds (output of the Blender build)
tools/blender/build_assets.py        Builds every 3D asset from code and renders it
```

**Model and view stay separate.** The engine resolves a whole turn in one call and knows nothing about the
interface. `TurnReport` snapshots the battle before an action and compares it with the state afterwards. From
that it works out which titans moved, which were hit or killed and by which weapons, how much damage each wall
took, and which titans spawned. `Battlefield` then replays the turn as a timed sequence of animations and
sounds, and reconciles with the engine's state at the end.

**The art is pre-rendered, like the sprites of early-2000s strategy games.** One Python script,
`tools/blender/build_assets.py`, builds every model in Blender and renders it. Titans are skin-modifier bodies
on an armature, posed frame by frame for idle, walk, attack and death cycles and rendered from the side into
sprite sheets. Armored titans get plated material, and the colossal titan gets raw muscle and glowing eyes. The
wall is rendered in four damage states, and the title screen is a full scene with the name carved into the
stone with boolean cuts. All surfaces use CC0 photo textures from [ambientCG](https://ambientcg.com) (see
[CREDITS.md](CREDITS.md)). To rebuild the art, run:

```bash
blender -b --factory-startup -P tools/blender/build_assets.py -- --samples 48
```

**Drawing stays cheap.** The game draws images, not geometry: each titan is one sprite per frame, and the lane
backgrounds, range marks and side panels sit on a separate canvas that is only redrawn when the game state
changes.

**Audio is synthesized.** Sound effects come from a small synthesizer (oscillators, filtered noise, envelopes
and a Schroeder reverb). The three music cues are original compositions rendered at start-up and played through
a software mixer that crossfades between them as the phase changes.

**The AI is bounded and fast.** The original AI ran an unbounded minimax search to the end of the game, so a
single move never finished: one move ran for more than 40 seconds without returning. `BattleAI` now tries
every legal move (pass, or any affordable weapon on any standing wall), simulates the next 8 turns for each,
and scores the result by kills, resources, wall health and the titan health left on the field. Titan spawning
is deterministic, so the simulation is exact. A move now takes about 8 ms on average.

| Strategy (easy) | Turns survived | Score |
| --- | --- | --- |
| Always end the turn | 46 | 0 |
| AI every turn | 63 | 3,035 |

## Tests

```bash
mvn test
```

This runs the four course test suites (709 tests) against the engine. CI runs them on Windows, macOS and Linux
on every push.

## Credits

Built by [Abdelrahman Anbar](https://github.com/abdelrahmananbar).

Inspired by *Attack on Titan* by Hajime Isayama. This is a non-commercial fan and student project and is not
affiliated with or endorsed by the rights holders. It contains no art, audio or other assets from the series:
the models, renders, music and sound effects are original, and the textures are CC0. See [CREDITS.md](CREDITS.md).
