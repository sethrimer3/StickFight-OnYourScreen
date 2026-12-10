# Notes for working on this repo

- **Build:** `./build.sh` (bare SDK tools, no Gradle; see README). Keep `javac -source 8 -target 8`, because build-tools 34's d8 fails on newer class files. Two patterns also break that d8: anonymous inner classes that capture locals, and non-static inner Views. Use named static nested classes instead.
- **Game logic is pure Java:** `World`, `Stick`, `StickBody`, `Bend` and `Sand` must stay free of Android imports so `tools/sim` can run them headless. Preview changes with `tools/sim/run.sh <seconds> <classes> <teams>` and look at the frames. Run `tools/sim/run.sh smoke` before pushing.
- **Units:** game pixels (1 = 3 dp) and fixed 50 Hz ticks. Edges are BOTTOM/RIGHT/TOP/LEFT. `World.D[e]` is the edge's outward "down" and `World.T[e]` its tangent (dir +1 = counter-clockwise).
- **Gravity rule:** everything falls toward its own surface. Only a stickman the user threw uses the accelerometer.
- **Overlay:** the full-screen pixel window must stay `FLAG_NOT_TOUCHABLE` with alpha 0.8. Android 12+ blocks touches passing through anything more opaque.
- **Art sources:** the user's own repos (sethrimer3/StickSimulation, StickBladeRPG, Breakout-BallsAndSquares, TowerDefense). When porting art or mechanics, follow those repos' code rather than inventing new styles.
- **Signing:** `signing/shared.jks` is a deliberately public shared key (the user chose this so every build installs over the last). It's the only keystore that belongs in the repo; any other keystore stays out (`*.jks` is git-ignored apart from that file). Don't change it, or builds stop installing as updates.
