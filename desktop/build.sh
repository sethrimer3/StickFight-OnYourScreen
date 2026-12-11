#!/usr/bin/env bash
# Builds the Windows desktop version.
#
#   desktop/build.sh            -> desktop/build/StickRanger.jar (runs anywhere with Java 22+)
#   desktop/build.sh package    -> desktop/build/app/StickRanger/  (StickRanger.exe plus its own
#                                  trimmed Java runtime: unzip anywhere and run, no install, no admin)
#
# Needs JDK 22 or newer (the overlay calls user32 through java.lang.foreign).
# With JDK 21 it builds with --enable-preview, for local checks only.
set -euo pipefail
cd "$(dirname "$0")/.."
S=src/com/seth/stickranger
OUT=desktop/build
rm -rf "$OUT" && mkdir -p "$OUT/cls" "$OUT/jar"

V=$(javac -version 2>&1 | sed -nE 's/^javac ([0-9]+).*/\1/p')
FLAGS=(--release "$V")
RUN=()
if [ "$V" -lt 22 ]; then FLAGS+=(--enable-preview -Xlint:-preview); RUN=(--enable-preview); fi

javac "${FLAGS[@]}" -encoding UTF-8 -d "$OUT/cls" \
    $S/StickBody.java $S/Stick.java $S/World.java $S/Bend.java $S/Sand.java $S/Fluid.java $S/Terrain.java $S/Topple.java $S/levels/*.java $S/Round.java \
    desktop/src/com/seth/stickranger/*.java
cp res/drawable-nodpi/green_slime.png "$OUT/cls/"
jar --create --file "$OUT/jar/StickRanger.jar" --main-class com.seth.stickranger.Desktop -C "$OUT/cls" .
java "${RUN[@]}" -Djava.awt.headless=true -cp "$OUT/cls" com.seth.stickranger.Icons "$OUT/StickRanger.ico" "$OUT/StickRanger.png"
cp "$OUT/jar/StickRanger.jar" "$OUT/StickRanger.jar"

if [ "${1:-}" = "package" ]; then
    case "$(uname -s)" in
        MINGW*|MSYS*|CYGWIN*) ICON="$OUT/StickRanger.ico" ;;
        *) ICON="$OUT/StickRanger.png" ;;
    esac
    jpackage --type app-image --name StickRanger --dest "$OUT/app" \
        --input "$OUT/jar" --main-jar StickRanger.jar --main-class com.seth.stickranger.Desktop \
        --icon "$ICON" --app-version "${APP_VERSION:-1.0.0}" --vendor "Stick Ranger" \
        --description "Pixel stickmen that live on the edges of your screen" \
        --add-modules java.base,java.desktop \
        --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=zip-6" \
        --java-options "--enable-native-access=ALL-UNNAMED ${RUN[*]:-}"
    echo "Built $OUT/app/StickRanger"
fi
ls -la "$OUT/StickRanger.jar"
