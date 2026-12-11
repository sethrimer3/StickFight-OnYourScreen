#!/usr/bin/env bash
# Headless preview: tools/sim/run.sh [seconds] [classes] [teams]   (see Sim.java)
set -euo pipefail
cd "$(dirname "$0")/../.."
S=src/com/seth/stickranger
rm -rf tools/sim/cls && mkdir -p tools/sim/cls
javac -d tools/sim/cls $S/StickBody.java $S/Stick.java $S/World.java $S/Bend.java $S/Sand.java $S/Fluid.java $S/Terrain.java $S/Topple.java $S/levels/*.java $S/Round.java tools/sim/Sim.java tools/sim/SmokeTest.java tools/sim/ResizeTest.java tools/sim/LevelTest.java tools/sim/StunTest.java tools/sim/PlayerTest.java tools/sim/ArmadilloTest.java tools/sim/TimeTest.java tools/sim/SidesTest.java tools/sim/TerrainTest.java tools/sim/EnemyTerrainTest.java tools/sim/GrabTest.java tools/sim/RoundTest.java tools/sim/ToppleTest.java tools/sim/MapTest.java
if [ "${1:-}" = "smoke" ]; then
    java -cp tools/sim/cls com.seth.stickranger.MapTest
    java -cp tools/sim/cls com.seth.stickranger.SmokeTest
    java -cp tools/sim/cls com.seth.stickranger.ResizeTest
    java -cp tools/sim/cls com.seth.stickranger.LevelTest
    java -cp tools/sim/cls com.seth.stickranger.StunTest
    java -cp tools/sim/cls com.seth.stickranger.PlayerTest
    java -cp tools/sim/cls com.seth.stickranger.ArmadilloTest
    java -cp tools/sim/cls com.seth.stickranger.TimeTest
    java -cp tools/sim/cls com.seth.stickranger.SidesTest
    java -cp tools/sim/cls com.seth.stickranger.TerrainTest
    java -cp tools/sim/cls com.seth.stickranger.EnemyTerrainTest
    java -cp tools/sim/cls com.seth.stickranger.GrabTest
    java -cp tools/sim/cls com.seth.stickranger.RoundTest
    java -cp tools/sim/cls com.seth.stickranger.ToppleTest
else
    rm -rf tools/sim/out
    java -cp tools/sim/cls com.seth.stickranger.Sim "$@"
fi
