<div align="center">

# Attack on Titans

**A turn-based lane-defense game in Java and JavaFX.**<br>
3D models pre-rendered into sprites, the way strategy games were drawn in the early 2000s.

[![Build](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml/badge.svg)](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml)
![Java 17](https://img.shields.io/badge/Java-17-C9A55A)
![JavaFX 21](https://img.shields.io/badge/JavaFX-21-6E8A5A)
![Blender](https://img.shields.io/badge/art-Blender%20%2B%20Cycles-B3412E)
![Tests](https://img.shields.io/badge/engine%20tests-709%20passing-6E8A5A)

<img src="docs/images/gameplay.gif" width="880" alt="One turn of play: cannons on three walls fire at titans crossing the plain while a titan strikes the third wall">

</div>

Titans cross the plain toward your walls. Each turn you place one weapon on one wall, or let the turn pass,
and then everything on the field acts at once: weapons fire, titans advance, and any titan that reaches a wall
starts tearing it down. The battle escalates through three phases until the last wall falls. You play for
score, and to hold out as long as you can.

## Play it

You need **JDK 17 or newer** and **Maven 3.9+**. Maven downloads JavaFX for you.

```bash
git clone https://github.com/abdelrahmananbar/AttackOnTitans.git
cd AttackOnTitans
mvn javafx:run
```

To build a standalone jar, run `mvn package` and start it with `java -jar target/attack-on-titans.jar`. Every
CI run also builds jars for Windows, macOS and Linux; download them from the run's page under
[Actions](https://github.com/abdelrahmananbar/AttackOnTitans/actions).

| Key | Action |
| --- | --- |
| <kbd>1</kbd> to <kbd>5</kbd>, or click a lane | Choose the wall to buy for |
| <kbd>Q</kbd> <kbd>W</kbd> <kbd>E</kbd> <kbd>R</kbd> | Buy a piercing cannon, sniper cannon, volley spread cannon or wall trap |
| <kbd>Space</kbd> | End the turn |
| <kbd>A</kbd> | Let the AI play one turn |
| <kbd>H</kbd> | How to play |
| <kbd>M</kbd> | Sound on or off |
| <kbd>Esc</kbd> | Back to the menu |

<table>
<tr>
<td width="50%"><img src="docs/screenshots/menu.jpg" alt="Title screen: the game's name carved into a stone wall at dusk, with titans walking past and a menu of stone buttons"></td>
<td width="50%"><img src="docs/screenshots/battle-hard-firing.jpg" alt="Hard mode in the Grumbling phase: five walls under a red sky"></td>
</tr>
<tr>
<td width="50%"><img src="docs/screenshots/help.jpg" alt="How to play panel listing the four weapons"></td>
<td width="50%"><img src="docs/screenshots/game-over.jpg" alt="Game over summary with score, turns survived and titans killed"></td>
</tr>
</table>

## How a battle works

**Easy** has 3 walls and 750 starting resources. **Hard** has 5 walls and 625. Every wall starts with 10,000
health. Killing titans earns resources and score.

| Titan | Health | Damage | Speed (m per turn) | Trait |
| --- | ---: | ---: | --- | --- |
| Pure | 100 | 15 | 10 | None |
| Abnormal | 100 | 20 | 15 | Strikes twice |
| Armored | 200 | 85 | 10 | Takes a quarter of the damage dealt to it |
| Colossal | 1,000 | 100 | 5, then 1 faster every turn | 60 m tall |

| Key | Weapon | Cost | Damage | Fires at |
| --- | --- | ---: | ---: | --- |
| <kbd>Q</kbd> | Piercing cannon | 25 | 10 | The 5 closest titans |
| <kbd>W</kbd> | Sniper cannon | 25 | 35 | The closest titan |
| <kbd>E</kbd> | Volley spread cannon | 100 | 5 | Every titan 20 to 50 m away |
| <kbd>R</kbd> | Wall trap | 75 | 100 | A titan standing at the wall |

Weapons fire on their own every turn. The battle runs in three phases: **Early** until turn 14, **Intense**
until turn 29, then **Grumbling**, which sends only colossal titans. From turn 35 on, the number of titans
arriving doubles every 5 turns. The sky reddens and the music changes with each phase.

## How it is built

```
src/main/java/game
├── engine/              Game rules: battle, lanes, walls, titans, weapons, CSV data loading
│   └── ai/BattleAI      Lookahead AI player
└── gui/                 JavaFX presentation
    ├── GameApp          Window, screen changes, keyboard routing
    ├── MenuView         Title screen
    ├── BattleView       HUD, weapon shop, turn flow, overlays
    ├── Battlefield      Canvas renderer and turn playback: sprites, projectiles, particles
    ├── TurnReport       Diffs the battle before and after a turn to know what to animate
    ├── Assets           Loads sprite sheets and their metadata
    └── audio/           Software mixer, synthesizer, sound effects and music
src/main/resources/game/gui/assets   Rendered sprites and backgrounds
tools/blender/build_assets.py        Builds and renders every 3D asset
```

### The engine knows nothing about the screen

The engine resolves a whole turn in a single call. To animate it, `TurnReport` takes a snapshot of the battle
before the player's action and compares it with the state afterwards. From the difference it works out which
titans moved and how far, which were hit or killed and by which weapons, how much damage each wall took, and
which titans spawned. `Battlefield` then replays the turn as a timed sequence of animations and sounds, and
syncs with the engine's state when the replay ends. The engine stays exactly as testable as before.

### An AI that answers in milliseconds

The original AI searched to the end of the game with unbounded minimax, so it never returned a move: one call
ran for more than 40 seconds before it was stopped. `BattleAI` tries every legal move (pass, or any affordable
weapon on any standing wall), simulates the next 8 turns for each, and scores the outcome by kills, resources,
wall health and the titan health left on the field. Spawning is deterministic, so the simulation is exact. A
move takes about 8 ms on average and 25 ms at worst.

| Strategy | Easy: turns survived | Easy: score | Hard: turns survived | Hard: score |
| --- | ---: | ---: | ---: | ---: |
| Always end the turn | 46 | 0 | 55 | 0 |
| Let the AI play every turn | 63 | 3,035 | 67 | 3,275 |

### Art: modelled in 3D, shipped as sprites

<img src="docs/images/titan-walk-cycles.png" width="600" alt="Walk cycles of the four titan types, eight frames each: pure, abnormal, armored and colossal">

Like the sprites in strategy games of the early 2000s, every titan, wall and weapon is a 3D model rendered
offline into images. One Python script, [`tools/blender/build_assets.py`](tools/blender/build_assets.py),
builds the whole set in Blender from code, with no hand-edited files:

- **Titans** are skin-modifier bodies on an armature, each type with its own build. Every frame is posed
  from code (idle, walk, attack and death) and rendered from the side with Cycles into a sprite sheet, along
  with the pixel position of the feet so the game can stand each titan on the ground.
- **Walls** are rendered in four damage states, from intact to rubble.
- **The title screen** is a full scene, with the game's name cut into the stone with boolean modifiers.
- **Surfaces** use CC0 photo textures from [ambientCG](https://ambientcg.com), projected onto the models. See
  [CREDITS.md](CREDITS.md).

To rebuild every asset (Blender 5.x; the textures are downloaded on first run):

```bash
blender -b --factory-startup -P tools/blender/build_assets.py -- --samples 48
```

### Drawing stays cheap

The game draws images, not geometry. A titan is a single sprite per frame. The lane backgrounds, range markers
and side panels sit on a separate canvas that is redrawn only when the game state changes, so each frame draws
only what moves. A late-game battle on hard mode holds 60 frames per second.

### Sound made from code

There are no audio files. A small synthesizer builds every sound effect from oscillators, filtered noise,
envelopes and a Schroeder reverb. The three music cues are original pieces in D minor, at 84, 112 and 132 beats
per minute, one for each phase. They are rendered when the game starts and played through a software mixer
that crossfades between them as the phase changes.

## Tests

```bash
mvn test
```

This runs the course's four test suites, 709 tests, against the engine. CI runs them on Windows, macOS and
Linux on every push.

## Background

This started as a project for a Java course at the German University in Cairo. The engine follows the course
specification and still passes all of its tests. This version replaces the original prototype interface with
the presentation described above, adds the pre-rendered art, sound and music, makes the AI usable, and turns
the project into a Maven build with continuous integration.

## Credits

Built by [Abdelrahman Anbar](https://github.com/abdelrahmananbar). Textures are CC0 from ambientCG; full
details are in [CREDITS.md](CREDITS.md).

Inspired by *Attack on Titan* by Hajime Isayama. This is a non-commercial fan and student project and is not
affiliated with or endorsed by the rights holders. It contains no art, audio or other assets from the series:
the models, renders, music and sound effects are original, and the textures are CC0.
