# StickFight: On Your Screen

An Android "desktop pet" app (shown as **Stick Ranger** on the phone): soft-body pixel stickmen live on the edges of your screen, drawn over every app. You can drag them, throw them, and set up four-team fights between them while slimes and bats wander in.

## What's in it

- **Soft-body stickmen:** 11 Verlet points held together by distance constraints, ported from StickSimulation. They stay upright by a balance of forces and walk by kicking the back knee. Each one clings to whichever screen edge he's on, walks around corners, and falls with the phone's real gravity only after you throw him.
- **Pixel look:** the whole scene is drawn on a low-res grid (1 game pixel = 3 dp) with Bresenham lines.
- **Teams:** yellow, red, blue and green. Different teams fight, and stickman-on-stickman damage has its own multiplier.
- **Weapons:**
    - Melee: sword (StickBladeRPG swing), or a staff that heals teammates.
    - Ranged: bow, shuriken (from Breakout-BallsAndSquares), blue flames (TowerDefense wizard fire), or a machine gun with tracers.
- **Classes that replace the weapons:**
    - Waterbender: tai-chi water whips, ice shards, ice walls.
    - Earthbender: everything is made of falling-sand grains (Powder Toy style). Boulders are gathered from loose grains, waves lift the ground as they pass, and stalagmites are packed grain by grain. Shots, blades, blasts and running feet knock grains loose.
    - Firebender: fireball combos, spinning fire kicks, flame jets, rocket leaps, lightning.
    - Tech: plasma blaster and cannon, homing micro-missiles, sweeping laser, jetpack hover, energy shield, blink teleport, energy blade.
- **Acrobatics:** ninja leaps with flips, mid-air attacks, dodge flips, combat rolls and afterimages.
- **Behaviour:** personalities, gaits (stroll, walk, run, limp), head tracking, breathing, fighting stance, flinches, retreating to healers, kiting, celebrating. Idle life includes waving, stretching, sitting and sleeping.
- **Death and respawn:** the body breaks into its bones. On respawn, god rays shine down and the bones fly back together. Respawn timing is configurable, or off.
- **Enemies:** green slimes (from StickBladeRPG) and pixel bats.

## Building

The project uses no Gradle. `build.sh` drives the Android SDK tools directly (aapt2, javac, d8, zipalign, apksigner).

```
export ANDROID_HOME=/path/to/android-sdk     # needs platforms;android-34 and build-tools;34.0.0
./build.sh                                   # -> StickRanger.apk
```

**Signing:** every build is signed with the shared key in `signing/shared.jks` (alias `stick`, password `stickpass`), so any APK, whether built locally or on GitHub, installs as an update over any other. The key is public on purpose. Because of that, only install Stick Ranger APKs you built or downloaded from this repo's own Actions runs. To sign with a different key instead, set `KEYSTORE`, `KEYSTORE_PASS` and `KEY_ALIAS`.

**On GitHub:** every push runs the workflow in `.github/workflows/build.yml`. It runs the headless smoke test, builds the APK and uploads it as the **StickRanger-apk** artifact (Actions tab, then a run, then Artifacts).

## Headless simulator

`World`, `Stick`, `StickBody` and `Bend` use no Android classes, so the game runs on a desktop JVM:

```
tools/sim/run.sh 20 tafW 0123    # 20 s; classes tech/water/fire/weapons; teams 0,1,2,3 -> tools/sim/out/*.png
tools/sim/run.sh smoke           # the CI physics check
```

## Layout

| File | What it holds |
|---|---|
| `src/.../StickBody.java` | The Verlet soft body: integration, constraints, walking, hand and pose biases. |
| `src/.../Stick.java` | Per-stickman state: team, loadout, class, health, acrobatics, mind. |
| `src/.../World.java` | Everything else in the scene: AI, weapons, enemies, projectiles, particles, death and respawn, and the pixel renderer. |
| `src/.../Bend.java` | The four classes (water, earth, fire, tech). |
| `src/.../Sand.java` | Falling-sand grid and free grains used by earthbending. |
| `src/.../StickService.java` | The overlay: a full-screen pass-through pixel layer, one touch target per stickman, and the accelerometer. |
| `src/.../MainActivity.java` | The settings screen. |
