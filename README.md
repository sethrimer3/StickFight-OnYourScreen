# StickFight: On Your Screen

An Android "desktop pet" app (shown as **Stick Ranger** on the phone): soft-body pixel stickmen live on the edges of your screen, drawn over every app. You can drag them, throw them, and set up four-team fights between them while slimes and bats wander in.

## What's in it

- **Soft-body stickmen:** 11 Verlet points held together by distance constraints, ported from StickSimulation. They stay upright by a balance of forces and walk by kicking the back knee. Each one clings to whichever screen edge he's on, walks around corners, and falls with the phone's real gravity only after you throw him.
- **Pixel look:** the whole scene is drawn on a low-res grid (1 game pixel = 3 dp) with Bresenham lines.
- **Teams:** yellow, red, blue and green. Different teams fight, and stickman-on-stickman damage has its own multiplier.
- **Weapons:**
    - Melee: sword (StickBladeRPG swing), a staff that heals teammates, fists (leaving thin burning trails), or fists and kicks (jab, cross, front kick, roundhouse combos). Or none: with no ranged weapon either he's a training dummy that never fights back.
    - Ranged: bow, plain shuriken (3 or 4 points, sticks where it lands and fades away after 5 s), exploding shuriken (from Breakout-BallsAndSquares: bursts into fiery darts), blue flames (TowerDefense wizard fire), or a machine gun with tracers. Or none: he walks up and fights hand to hand.
- **Classes that replace the weapons:**
    - Waterbender: tai-chi water whips, a lobbed water ball, a geyser that erupts under an enemy, a tidal wave rolling along the ground, ice shards that stick where they land and melt, and ice walls that melt into puddles. The water is real falling-sand water: it splashes, flows into puddles and soaks away.
    - Earthbender: everything is made of falling-sand grains (Powder Toy style). Boulders are gathered from loose grains, waves lift the ground as they pass, and stalagmites are packed grain by grain. Shots, blades, blasts and running feet knock grains loose.
    - Firebender: fireball combos, spinning fire kicks, flame jets, rocket leaps, a fire nova, a lobbed fire bomb that rains burning embers onto the ground, a wall of fire, and lightning. Fire turns water into rising steam, and fireballs die in puddles. Fire breaks up like a powder toy: fireballs trail and burst into flame pixels, and flame clouds crumble into them as they burn out. Each pixel rises and flickers on its own random lifespan, cooling from white-yellow through orange and red to smoke (the blue flamethrower's pixels cool through blues).
    - Tech: plasma blaster and cannon, homing micro-missiles, sweeping laser, jetpack hover, big rocket-boot jumps across the screen, energy shield, blink teleport, energy blade. Played with the keyboard, holding up keeps the rocket boots firing until the fuel runs out.
- **Stuns (rare moves):** a waterbender can shoot ice spikes out of the ground or raise a column of water that freezes solid; an earthbender raises stone spikes; a firebender throws wild lightning that wanders, misses or jumps to someone else. Ice and stone hold any limb they catch frozen in place until they melt, crumble or break; a frozen torso freezes the whole stickman. Lightning leaves limbs zapped: they go slack and flop with electricity crackling on them, and a zapped torso drops him in a heap. A stunned limb can't do its job: no weapon or bending with a stunned arm (benders need both hands; the fire kick needs legs), no walking, leaping or dodging on stunned legs. Grabbing a stickman breaks him free.
- **Acrobatics:** ninja leaps with flips, mid-air attacks, dodge flips, combat rolls and afterimages.
- **Sides of the screen:** switch off any side (bottom, right, top, left) and stickmen and armadillos keep off it. With "Stay on the side I put them on", a stickman you put (or throw) onto a side makes it his home: he stays there, and if he's knocked off he fights his way back, walking round or leaping. Pick him up and put him somewhere else to change that.
- **Behaviour:** personalities, gaits (stroll, walk, run, limp), head tracking, breathing, fighting stance, flinches, retreating to healers, kiting, celebrating. Idle life includes waving, stretching, sitting and sleeping.
- **Level ups (optional, in settings):** every stickman kill, or every 5 slimes, bats or armadillos, levels a stickman up. His level shows in a pixel font beside his health bar, and god rays shine down on him as he levels up. Each level makes a random stat of his weapon 10% better, choosing only stats that fit it: damage, attack speed, projectile speed, sword length, or healing for the staff. One time in ten it's a rare upgrade instead: an extra arrow, star, bullet or flame per shot, or a 25% jump for melee and benders. Stats are capped (damage at 3×) so nobody becomes unbeatable. Turning it off resets everyone.
- **Time speed:** a slider from 100% down to 0% in 10% steps (both settings screens). The simulation itself is unchanged; it just gets fed game time more slowly, and every frame is drawn between the last tick and the next, so slow motion stays smooth instead of stepping. At 0% everything holds still.
- **Level select** in Terrain offers Grasslands, Flower Hills, Floating Islands, Mountain, Mountains and City. Each preview uses seed 731. A fresh round rolls a new seed, shown at the bottom left. To restore the same layout, select the same level and grid size, enter the number and choose **Replay seed**. **F6** on desktop or **New landscape** rolls another map. On Floating Islands, rock separated from its glowing crystal falls as one solid chunk that tumbles and rolls (see falling terrain below).
- **Terrain** (None / Some / Lots): hills that grow in from the sides that are on (dirt under grass, rocks, grass blades and flowers), floating islands (some with a tree, roots dangling underneath), icicles hanging from the top and the odd steel ledge. It's all on the same pixel grid as the sand, water and fire, with powder-toy physics: fire spreads through grass, leaves and wood (grass burns down to scorched dirt, wood to falling ash), water douses it, ice melts into water and water freezes into ice (that thaws again), plants frost over and shatter, and blasts, blades, shots and fast limbs break dirt, rock and wood into falling debris; grass and flowers get trampled. Steel never breaks, and "Indestructible" stops anything breaking. "New landscape" lays out a different one. Sizes are fractions of the screen, so a big monitor gets big hills and islands. Floating islands drift on slow loops, carrying whoever's standing on them. Everything else obeys gravity: terrain stays up only while it's connected to a side that's on, a steel girder, or the glowing gravity crystal in a floating island's heart. Cut a tower through, burn out a tree trunk or smash an island's crystal, and the loose piece comes down as one solid chunk that falls, tips over its edges and rolls, keeping its pixel art crisp as it turns (nearest-pixel rotation, never blurred), lands square when it lands nearly square, and hurts whoever it lands on; shots and blasts chip it and shove it. Once it's still it becomes ordinary terrain again. Now and then a spring opens in a cliff and pours a waterfall; its water soaks away soon after landing so it never floods, and hitting the spring stops it.
- **Rounds**: Free play (the endless fight), First to N KOs, Timed: most KOs, or Timed: most damage, with KOs to win (1–20) and round length (1–15 min). Outside free play a clock and everyone's score sit at the top of the screen; with respawn off, the last one standing wins; two or more stickmen on the same team make it a team battle, where teammates share one score (their KOs or damage add up, shown per team on the scoreboard, podium and graphs) and nobody gets credit for hitting a teammate; when every stickman is on one team, monsters count as KOs. A round ends with GAME! in slow motion, then a results screen in the game's pixels: a podium (the winner jumping with a crown, the others clapping), confetti, the scores, graphs of KOs and damage over the round and a timeline of every KO, fall and level up. The next round starts after about 20 seconds (click or tap to skip).
- **Grab size** (Off, 2–16 px): the mouse (or a finger on the phone) picks up a circle of dirt, sand and rock that size, tearing it out of hills and islands; drag it about and let go to throw it, knocking over whatever it hits. With Off, only stickmen can be picked up. (On the overlay, clicks only stop at terrain while grabbing is on.)
- **Death and respawn:** the body breaks into its bones. On respawn, god rays shine down and the bones fly back together. Respawn timing is configurable, or off.
- **Enemies:** green slimes (from StickBladeRPG), pixel bats, and armadillos that trundle along the edges, then curl into an armoured ball and roll fast round the screen (smoothly through the corners), bowling stickmen over. Curled up they can't be hurt.

## Building

The project uses no Gradle. `build.sh` drives the Android SDK tools directly (aapt2, javac, d8, zipalign, apksigner).

```
export ANDROID_HOME=/path/to/android-sdk     # needs platforms;android-34 and build-tools;34.0.0
./build.sh                                   # -> StickRanger.apk
```

**Signing:** every build is signed with the shared key in `signing/shared.jks` (alias `stick`, password `stickpass`), so any APK, whether built locally or on GitHub, installs as an update over any other. The key is public on purpose. Because of that, only install Stick Ranger APKs you built or downloaded from this repo's own Actions runs. To sign with a different key instead, set `KEYSTORE`, `KEYSTORE_PASS` and `KEY_ALIAS`.

**On GitHub:** every push runs the workflow in `.github/workflows/build.yml`. It runs the headless smoke test, builds the APK and uploads it as the **StickRanger-apk** artifact (Actions tab, then a run, then Artifacts).

## Windows desktop version

The same stickmen, on a Windows desktop. They walk along the screen edges and the top of the taskbar, drawn in a see-through, always-on-top window. Clicks pass straight through to your apps everywhere except on a stickman, so you can grab and throw them with the mouse. A tray icon opens the settings (the same options as the phone) and has Spawn, Hide and Quit. With more than one monitor, pick the one they walk on under **Where they live → Screen** in the settings, or from the tray's **Desktop screen** menu. Screens are numbered left to right; if the chosen one is unplugged they move to the main screen until it's back.

Or put them **in a window** instead: an ordinary window with a black background that you can move and resize. The stickmen fight along its edges, and the arena follows the window's size live, down to a tiny 96 × 72 pixels. Pick it under **Where they live** in the settings, from the tray menu, or start with `StickRanger.exe --window`. Right-click inside the window for a menu; closing it quits.

**Players and controllers (Controls tab):** up to four players, each with a device and the stickman he plays: keyboard & mouse (WASD, J, K, space; the mouse aims in window mode), a second keyboard set (arrows, period, slash, right shift), up to four Xbox controllers (USB or Bluetooth, through XInput) and up to eight other game controllers (PlayStation and generic pads, through Windows' joystick API, with a PlayStation button layout option). Nothing to install.

**Custom controls:** "Customize controls..." on each player rebinds every action (move, jump, attack, special and the four aim directions) to any key, button, stick direction, trigger or d-pad direction, with Set, Add (a second key for the same action) and Clear, and Reset to defaults. Bindings are kept per player and per kind of device.

**Aiming:** the second stick (by default the right stick; or the mouse in window mode, or any aim keys you bind) aims every attack, with a faint dotted aiming line: swords and fists swing that way, arrows, stars, bullets, flames and bending moves go that way. (Things that don't point anywhere, like the tech's shield or the fire nova, aren't affected.)

**Playing:** W/A/S/D (or the arrow keys) walk him along his wall; the key pointing away from his wall jumps, and pressing it again in the air double-jumps. J attacks (a swing or punch the way you're holding), K is the special: hold it to keep firing his ranged weapon, or for benders a move picked by the direction you hold (neutral, sideways, up or down, Smash-style). On the desktop overlay the keys work whatever window you're in, so untick it to type normally.

**Active and Reset round:** tick "Active" on each stickman you want out. Reset round puts everyone back on their feet and wipes levels, stats and the screen.

**Settings tabs:** Screen (where they live, which sides, time speed, this computer), Stickmen, Enemies, Controls, Stats and Help.

**Stats tab (phone and desktop):** a live table of every stickman (level, kills, deaths, K/D, enemies killed, damage dealt and taken), and sections that open and close: damage and level graphs over the last ten minutes, kills and deaths as bars, a donut of who's dealt the damage, and each stickman's level-up boons.

**Dark mode** is on by default (Settings > This computer).

It needs no admin rights: it's a portable folder with its own Java runtime, and it keeps its settings in `%APPDATA%\StickRanger`. "Start when I sign in to Windows" puts a small launcher in your own Startup folder.

**Get it:** Actions tab, then a run, then download **StickRanger-windows**. Unzip it anywhere (Documents is fine) and run `StickRanger\StickRanger.exe`. The exe isn't code-signed, so Windows may show "Windows protected your PC" the first time: click **More info**, then **Run anyway**. Computers locked down to approved apps only may block it outright.

**Build it yourself** (JDK 22 or newer; the overlay calls user32 through `java.lang.foreign`, so no JNA):

```
desktop/build.sh            # -> desktop/build/StickRanger.jar
desktop/build.sh package    # -> desktop/build/app/StickRanger/ (portable, with its own runtime)
```

## Headless simulator

`World`, `Stick`, `StickBody`, `Bend`, `Sand` and `Fluid` use no Android classes, so the game runs on a desktop JVM:

```
tools/sim/run.sh 20 tafW 0123    # 20 s; classes tech/water/fire/weapons; teams 0,1,2,3 -> tools/sim/out/*.png
tools/sim/run.sh smoke           # the CI checks: battles, live resizing down to the window minimum, level ups
```

## Layout

| File | What it holds |
|---|---|
| `src/.../StickBody.java` | The Verlet soft body: integration, constraints, walking, hand and pose biases. |
| `src/.../Stick.java` | Per-stickman state: team, loadout, class, health, acrobatics, mind. |
| `src/.../World.java` | Everything else in the scene: AI, weapons, enemies, projectiles, particles, death and respawn, and the pixel renderer. |
| `src/.../Bend.java` | The four classes (water, earth, fire, tech). |
| `src/.../Sand.java` | Falling-sand grid and free grains used by earthbending. |
| `src/.../Fluid.java` | Falling-sand water, steam and burning embers, on a grid of their own over the sand. |
| `src/.../StickService.java` | The overlay: a full-screen pass-through pixel layer, one touch target per stickman, and the accelerometer. |
| `src/.../MainActivity.java` | The settings screen. |
| `desktop/src/.../Desktop.java` | The Windows overlay: see-through window, click-through outside the stickmen, tray icon, settings file. |
| `desktop/src/.../DesktopSettings.java` | The Windows settings window. |
| `desktop/src/.../Win32.java` | The few user32 calls (window styles), made through Java's foreign function API. |
