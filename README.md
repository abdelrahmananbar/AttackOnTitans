<div align="center">

# Attack on Titans

**An object-oriented lane-defense game in Java, built for an OOP course and finished as a full game.**<br>
JavaFX front end, 3D models pre-rendered into sprites, sound synthesized in code.

[![Build](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml/badge.svg)](https://github.com/abdelrahmananbar/AttackOnTitans/actions/workflows/build.yml)
![Java 17](https://img.shields.io/badge/Java-17-C9A55A)
![JavaFX 21](https://img.shields.io/badge/JavaFX-21-6E8A5A)
![Tests](https://img.shields.io/badge/engine%20tests-709%20passing-6E8A5A)

<img src="docs/images/gameplay.gif" width="880" alt="One turn of play: cannons on three walls fire at titans crossing the plain while a titan strikes the third wall">

</div>

Titans cross the plain toward your walls. Each turn you place one weapon on one wall, or let the turn pass,
and then everything on the field acts at once: weapons fire, titans advance, and any titan that reaches a wall
starts tearing it down. The battle escalates until the last wall falls. You play for score, and to hold out as
long as you can.

The game engine is the core of an object-oriented programming course project: a small class hierarchy where
titans, walls and weapons interact only through interfaces, and each special titan type changes the rules by
overriding a single method. [Object-oriented design](#object-oriented-design) explains it class by class.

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

## Object-oriented design

### The class model

```mermaid
classDiagram
    direction TB
    class Attacker {
        <<interface>>
        +getDamage() int
        +attack(Attackee target) int
    }
    class Attackee {
        <<interface>>
        +getCurrentHealth() int
        +getResourcesValue() int
        +isDefeated() boolean
        +takeDamage(int damage) int
    }
    class Mobil {
        <<interface>>
        +getDistance() int
        +getSpeed() int
        +hasReachedTarget() boolean
        +move() boolean
    }
    class Titan {
        <<abstract>>
        -int currentHealth
        -int distanceFromBase
        -int speed
        +compareTo(Titan other) int
        +deepClone()* Titan
    }
    class Weapon {
        <<abstract>>
        +turnAttack(PriorityQueue~Titan~ titans)* int
        +deepClone()* Weapon
    }
    class AbnormalTitan {
        +attack(Attackee target) int
    }
    class ArmoredTitan {
        +takeDamage(int damage) int
    }
    class ColossalTitan {
        +move() boolean
    }
    class Lane {
        -int dangerLevel
        +compareTo(Lane other) int
    }

    Attacker <|.. Titan
    Attackee <|.. Titan
    Mobil <|.. Titan
    Attacker <|.. Weapon
    Attackee <|.. Wall
    Titan <|-- PureTitan
    Titan <|-- AbnormalTitan
    Titan <|-- ArmoredTitan
    Titan <|-- ColossalTitan
    Weapon <|-- PiercingCannon
    Weapon <|-- SniperCannon
    Weapon <|-- VolleySpreadCannon
    Weapon <|-- WallTrap
    Battle "1" *-- "3..5" Lane
    Lane "1" *-- "1" Wall
    Lane "1" o-- "*" Titan
    Lane "1" o-- "*" Weapon
    Battle --> WeaponFactory
    WeaponFactory --> WeaponRegistry
    WeaponRegistry ..> Weapon : builds
```

The model is built around **what objects can do** rather than what they are. Three small interfaces describe
the capabilities in a battle:

- `Attacker`: has damage and can attack an `Attackee`.
- `Attackee`: has health, can take damage, and reports when it is defeated.
- `Mobil`: has a distance and a speed, and can move.

A titan is all three. A wall is only an `Attackee`, and a weapon is only an `Attacker`. Because the shared
behaviour lives in **default methods** on the interfaces, a titan striking a wall and a cannon hitting a titan
run the same code. The cannon never needs to know it is hitting a titan, and the titan never needs to know it
is hitting a wall:

```java
public interface Attacker {
    int getDamage();

    default int attack(Attackee target) {
        return target.takeDamage(getDamage());
    }
}
```

### One overridden method per titan type

The pure titan uses the inherited behaviour as it is. Each of the other three types changes the rules by
overriding exactly one inherited method, and nothing else in the engine checks which type it is dealing with:

```java
public class ArmoredTitan extends Titan {
    @Override
    public int takeDamage(int damage) {
        return super.takeDamage(damage / 4);    // armor absorbs three quarters of every hit
    }
}

public class ColossalTitan extends Titan {
    @Override
    public boolean move() {
        boolean moveResult = super.move();
        this.setSpeed(this.getSpeed() + 1);     // gets faster every turn
        return moveResult;
    }
}
```

`AbnormalTitan` overrides `attack` to strike twice, and each weapon implements the abstract `turnAttack` with
its own targeting rule. The lane then drives all of them through their common types:

```java
for (Weapon w : this.getWeapons())
    resourcesGathered += w.turnAttack(this.getTitans());   // whichever weapon this is

for (Titan t : this.getTitans())
    if (t.hasReachedTarget())
        resourcesGathered += t.attack(this.getLaneWall());  // whichever titan this is
```

### Where each OOP concept lives

| Concept | Where it is used |
| --- | --- |
| **Abstraction** | `Titan` and `Weapon` are abstract. Every weapon has a `turnAttack`, but only the subclasses decide whom it hits: the 5 closest titans, the closest one, everyone 20 to 50 m away, or a titan at the wall. |
| **Interfaces with default methods** | `Attacker`, `Attackee` and `Mobil` hold the shared combat and movement logic once, for titans, walls and weapons alike. |
| **Inheritance** | Four titan classes extend `Titan`, and four weapon classes extend `Weapon`. |
| **Polymorphism (overriding)** | `AbnormalTitan.attack`, `ArmoredTitan.takeDamage` and `ColossalTitan.move` change the game's rules without one `instanceof` check in the engine. |
| **Overloading** | `WeaponFactory.addWeaponToShop` has three overloads: code and price; plus damage and name; plus a minimum and maximum range for the volley cannon. |
| **Encapsulation** | All state is private, values that never change are `final`, and setters guard their invariants: `setCurrentHealth` never lets health go below zero. |
| **`Comparable` with collections** | `Titan` orders by distance, so each lane keeps its titans in a `PriorityQueue` that always yields the closest one first, which is exactly what the cannons need. `Lane` orders by danger level, so the battle's `PriorityQueue<Lane>` sends each new wave to the least threatened wall. |
| **Factory** | `WeaponFactory` builds weapons from codes loaded from `weapons.csv` through `WeaponRegistry`, and returns the weapon with the remaining resources in a `FactoryResponse`. `TitanRegistry` spawns titans the same way from `titans.csv`. |
| **Custom exceptions** | Game rule violations are checked exceptions under an abstract `GameActionException`: `InsufficientResourcesException` and `InvalidLaneException`. The interface catches each one and explains it to the player. A bad data file raises `InvalidCSVFormat`, a subclass of `IOException`. |
| **Prototype (deep cloning)** | `Titan` and `Weapon` declare an abstract `deepClone()`, and every subclass returns its own type through a covariant return type. The AI copies the whole battle this way and simulates future turns on the copy without touching the real game. |
| **Separation of model and view** | The engine has no JavaFX imports. The interface only calls the engine's public methods and reads its state, so the engine stays exactly as testable as it was for the course. |

### A turn, object by object

When the player ends the turn, `Battle.performTurn()` sends the same messages to every object, and each one
responds in its own way:

1. **Move.** Every lane calls `move()` on its titans. Colossal titans speed up as they go.
2. **Weapons fire.** Every lane calls `turnAttack(...)` on its weapons, passing its priority queue of titans.
   Killed titans pay out their `getResourcesValue()` as resources and score.
3. **Titans attack.** Titans at the wall call `attack(wall)`. Abnormal titans strike twice, and the wall takes
   the damage through the same `Attackee` interface the titans use.
4. **New titans arrive.** The battle polls its lane queue for the least dangerous lane and adds the next wave
   there.
5. **Danger is recomputed.** Each lane updates its danger level and is re-inserted, so the queue is ordered for
   next turn.
6. **The phase advances.** At turns 15 and 30 the battle moves to the next phase, and from turn 35 on, the
   number of titans arriving doubles every 5 turns.

### Verified by the course's tests

The course's four JUnit suites, 709 tests, check the design as well as the behaviour. Using reflection, they
verify each class's superclass and interfaces, that fields are `private` and `final` where they should be,
that the right classes are abstract, and that every method has the expected signature. All 709 still pass,
and CI runs them on Windows, macOS and Linux on every push:

```bash
mvn test
```

## Game rules

**Easy** has 3 walls and 750 starting resources. **Hard** has 5 walls and 625. Every wall starts with 10,000
health.

| Titan | Health | Damage | Speed (m per turn) | Behaviour | Overrides |
| --- | ---: | ---: | --- | --- | --- |
| Pure | 100 | 15 | 10 | None | Nothing |
| Abnormal | 100 | 20 | 15 | Strikes twice | `attack` |
| Armored | 200 | 85 | 10 | Takes a quarter of the damage dealt to it | `takeDamage` |
| Colossal | 1,000 | 100 | 5, then 1 faster every turn | Speeds up as it walks | `move` |

| Key | Weapon | Cost | Damage | Fires at |
| --- | --- | ---: | ---: | --- |
| <kbd>Q</kbd> | Piercing cannon | 25 | 10 | The 5 closest titans |
| <kbd>W</kbd> | Sniper cannon | 25 | 35 | The closest titan |
| <kbd>E</kbd> | Volley spread cannon | 100 | 5 | Every titan 20 to 50 m away |
| <kbd>R</kbd> | Wall trap | 75 | 100 | A titan standing at the wall |

The battle runs in three phases: **Early** until turn 14, **Intense** until turn 29, then **Grumbling**,
which sends only colossal titans. The sky reddens and the music changes with each phase.

## Beyond the course

The course specified the engine. Everything below was added on top of it without changing its class design.

### An AI that answers in milliseconds

The original AI searched to the end of the game with unbounded minimax, so it never returned a move: one call
ran for more than 40 seconds before it was stopped. `BattleAI` tries every legal move (pass, or any affordable
weapon on any standing wall). For each one it deep-clones the battle, plays the move and the next 8 turns on
the copy, and scores the result by kills, resources, wall health and the titan health left on the field.
Spawning is deterministic, so the simulation is exact. A move takes about 8 ms on average and 25 ms at worst.

| Strategy | Easy: turns survived | Easy: score | Hard: turns survived | Hard: score |
| --- | ---: | ---: | ---: | ---: |
| Always end the turn | 46 | 0 | 55 | 0 |
| Let the AI play every turn | 63 | 3,035 | 67 | 3,275 |

### Turn playback

The engine resolves a whole turn in a single call, so `TurnReport` takes a snapshot of the battle before the
player's action and compares it with the state afterwards. From the difference it works out which titans moved,
which were hit or killed and by which weapons, how much damage each wall took, and which titans spawned.
`Battlefield` replays that as a timed sequence of animations and sounds, then syncs with the engine's state.

### Art: modelled in 3D, shipped as sprites

<img src="docs/images/titan-walk-cycles.png" width="600" alt="Walk cycles of the four titan types, eight frames each: pure, abnormal, armored and colossal">

Like the sprites in strategy games of the early 2000s, every titan, wall and weapon is a 3D model rendered
offline into images. One Python script, [`tools/blender/build_assets.py`](tools/blender/build_assets.py),
builds the whole set in Blender from code. Titans are skin-modifier bodies on an armature, posed frame by frame
for idle, walk, attack and death cycles. Walls are rendered in four damage states, and the title screen is a
full scene with the name cut into the stone. Surfaces use CC0 photo textures from
[ambientCG](https://ambientcg.com); see [CREDITS.md](CREDITS.md). To rebuild every asset with Blender 5.x:

```bash
blender -b --factory-startup -P tools/blender/build_assets.py -- --samples 48
```

The game draws images, not geometry. Lane backgrounds, range markers and side panels sit on a separate canvas
that is redrawn only when the game state changes, so a late-game battle on hard mode holds 60 frames per
second.

### Sound made from code

There are no audio files. A small synthesizer builds every sound effect from oscillators, filtered noise,
envelopes and a Schroeder reverb. The three music cues, one per phase, are original pieces in D minor, rendered
when the game starts and crossfaded by a software mixer as the phase changes.

## Project layout

```
src/main/java/game
├── engine/                 The course's object model
│   ├── interfaces/         Attacker, Attackee, Mobil
│   ├── titans/             Titan and its four subclasses, TitanRegistry
│   ├── weapons/            Weapon and its four subclasses, WeaponRegistry
│   │   └── factory/        WeaponFactory, FactoryResponse
│   ├── base/               Wall
│   ├── lanes/              Lane
│   ├── exceptions/         GameActionException and its subclasses, InvalidCSVFormat
│   ├── dataloader/         Reads titans.csv and weapons.csv
│   ├── ai/                 BattleAI
│   └── Battle              Runs the turn loop
└── gui/                    JavaFX presentation: screens, battlefield renderer, audio
src/test/java/game/tests    The course's four test suites
tools/blender               Builds and renders every 3D asset
```

## Background

This started as a project for the object-oriented programming course at the German University in Cairo. The
engine follows the course specification and still passes all of its tests. This version replaces the original
prototype interface with the presentation described above, adds the pre-rendered art, sound and music, makes
the AI usable, and turns the project into a Maven build with continuous integration.

## Credits

Built by [Abdelrahman Anbar](https://github.com/abdelrahmananbar). Textures are CC0 from ambientCG; full
details are in [CREDITS.md](CREDITS.md).

Inspired by *Attack on Titan* by Hajime Isayama. This is a non-commercial fan and student project and is not
affiliated with or endorsed by the rights holders. It contains no art, audio or other assets from the series:
the models, renders, music and sound effects are original, and the textures are CC0.
