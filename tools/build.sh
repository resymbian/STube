#!/usr/bin/env bash
# Build STube for MIDP 2.0 / CLDC 1.1 handsets.
#
#   ./tools/build.sh
#   ./tools/build.sh -ArtifactName STube-1.0.0
#
# Output: dist/<ArtifactName>.jar and .jad. The classes are compiled against
# the CLDC/MIDP boot classpath, preverified with ProGuard -microedition, and
# packaged with the resources from res/.
set -eu

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ARTIFACT="STube-1.0.0"
VERSION="1.0.0"
VENDOR="resymbian"
MIDLET="stube.app.StubeMidlet"

while [ $# -gt 0 ]; do
    case "$1" in
        -ArtifactName) ARTIFACT="$2"; shift 2 ;;
        -Version)      VERSION="$2"; shift 2 ;;
        -Vendor)       VENDOR="$2"; shift 2 ;;
        -h|--help)
            sed -n '2,12p' "$0"
            exit 0 ;;
        *) echo "unknown option: $1" >&2; exit 2 ;;
    esac
done

# --- toolchain --------------------------------------------------------------
# A JDK 8 is the safe choice for -source 1.3. Newer JDKs dropped that language
# level. Fall back to whatever javac is on PATH, which at least catches syntax
# errors while writing code.
if [ -z "${JDK8_HOME:-}" ] && [ -n "${JAVA_HOME:-}" ]; then
    JDK8_HOME="$JAVA_HOME"
fi

if [ -n "${JDK8_HOME:-}" ] && [ -x "$JDK8_HOME/bin/javac" ]; then
    JAVAC="$JDK8_HOME/bin/javac"
    JAVA="$JDK8_HOME/bin/java"
    JAR="$JDK8_HOME/bin/jar"
elif [ -x "$ROOT/../resygram/.tools/jdk8/bin/javac" ]; then
    JDK8_HOME="$ROOT/../resygram/.tools/jdk8"
    JAVAC="$JDK8_HOME/bin/javac"
    JAVA="$JDK8_HOME/bin/java"
    JAR="$JDK8_HOME/bin/jar"
else
    JAVAC="javac"
    JAVA="java"
    JAR="jar"
fi

# Compile-time CLDC 1.1 + MIDP 2.0 API. MicroEmulator's jars are used because
# they also contain a runtime for the desktop harness; they are never packaged.
if [ -n "${MIDP_CP:-}" ]; then
    BOOT_CP="$MIDP_CP"
elif [ -f "$ROOT/sdk/microemu-cldc-2.0.4.jar" ]; then
    SDK="$ROOT/sdk"
    BOOT_CP="$SDK/microemu-cldc-2.0.4.jar:$SDK/microemu-midp-2.0.4.jar"
else
    SDK="$ROOT/../resygram/sdk"
    BOOT_CP="$SDK/microemu-cldc-2.0.4.jar:$SDK/microemu-midp-2.0.4.jar"
fi
# MicroEmulator's CLDC jar supplies the API but not java.lang.*; the JDK 8
# rt.jar completes the boot classpath. Device builds are still written against
# CLDC 1.1 only, and tools/check-api is not needed because javac sees the
# MicroEmulator classes first.
RT_JAR=""
if [ -n "${JDK8_HOME:-}" ]; then
    if [ -f "$JDK8_HOME/jre/lib/rt.jar" ]; then
        RT_JAR="$JDK8_HOME/jre/lib/rt.jar"
    elif [ -f "$JDK8_HOME/lib/rt.jar" ]; then
        RT_JAR="$JDK8_HOME/lib/rt.jar"
    fi
fi
if [ -z "$RT_JAR" ]; then
    RT_JAR="$(find "${JAVA_HOME:-/usr/lib/jvm}" -name 'rt.jar' 2>/dev/null | head -n 1 || true)"
fi
if [ -n "$RT_JAR" ]; then
    BOOT_CP="$BOOT_CP:$RT_JAR"
fi
if [ ! -f "${BOOT_CP%%:*}" ]; then
    echo "CLDC/MIDP jars not found: $BOOT_CP" >&2
    echo "Run ./tools/bootstrap.sh or set MIDP_CP=/path/to/cldc.jar:/path/to/midp.jar" >&2
    exit 1
fi

if [ -n "${PROGUARD_JAR:-}" ]; then
    PROGUARD="$PROGUARD_JAR"
elif [ -f "$ROOT/sdk/proguard-7.4.2/lib/proguard.jar" ]; then
    PROGUARD="$ROOT/sdk/proguard-7.4.2/lib/proguard.jar"
else
    PROGUARD="$ROOT/../resygram/sdk/proguard-7.4.2/lib/proguard.jar"
fi
if [ ! -f "$PROGUARD" ]; then
    echo "ProGuard not found: $PROGUARD (run ./tools/bootstrap.sh or set PROGUARD_JAR)" >&2
    exit 1
fi

BUILD="$ROOT/build"
CLASSES="$BUILD/classes"
PREVER="$BUILD/preverified"
DIST="$ROOT/dist"
rm -rf "$CLASSES" "$PREVER"
mkdir -p "$CLASSES" "$PREVER" "$DIST"

# --- compile ----------------------------------------------------------------
find "$ROOT/src" -name '*.java' | sort > "$BUILD/sources.txt"
if [ ! -s "$BUILD/sources.txt" ]; then
    echo "no sources under src/" >&2
    exit 1
fi

echo "==> compiling $(wc -l < "$BUILD/sources.txt") source files"
"$JAVAC" -source 1.3 -target 1.1 -nowarn -encoding UTF-8 \
    -bootclasspath "$BOOT_CP" -d "$CLASSES" @"$BUILD/sources.txt"

# --- preverify --------------------------------------------------------------
echo "==> preverifying"
IFS=: read -r -a BOOT_JARS <<< "$BOOT_CP"
PG_ARGS=("-injars" "$CLASSES" "-outjars" "$PREVER" "-microedition"
         "-dontshrink" "-dontoptimize" "-dontobfuscate" "-dontwarn"
         "-keep" "class $MIDLET { public <init>(); }")
for jar in "${BOOT_JARS[@]}"; do
    PG_ARGS+=("-libraryjars" "$jar")
done
PG_LOG="$BUILD/proguard.log"
if ! "$JAVA" -jar "$PROGUARD" "${PG_ARGS[@]}" > "$PG_LOG" 2>&1; then
    cat "$PG_LOG" >&2
    echo "ProGuard failed" >&2
    exit 1
fi
grep -Ev '^(ProGuard|Copyright|^$)' "$PG_LOG" || true

if ! find "$PREVER" -name '*.class' | grep -q .; then
    echo "preverification produced no classes" >&2
    exit 1
fi

# --- package ----------------------------------------------------------------
cp -R "$ROOT/res/." "$PREVER/"

MANIFEST="$BUILD/MANIFEST.MF"
cat > "$MANIFEST" <<EOF
Manifest-Version: 1.0
MIDlet-1: STube, /icon.png, $MIDLET
MIDlet-Name: STube
MIDlet-Version: $VERSION
MIDlet-Vendor: $VENDOR
MIDlet-Icon: /icon.png
MIDlet-Description: YouTube for your Nokia, with native video streaming and a built-in music player.
MIDlet-Permissions-Opt: javax.microedition.io.Connector.http, javax.microedition.io.Connector.socket
MicroEdition-Configuration: CLDC-1.1
MicroEdition-Profile: MIDP-2.0
Created-By: STube build
EOF

JARFILE="$DIST/$ARTIFACT.jar"
"$JAR" cfm "$JARFILE" "$MANIFEST" -C "$PREVER" .
SIZE=$(wc -c < "$JARFILE" | tr -d ' ')

cat > "$DIST/$ARTIFACT.jad" <<EOF
MIDlet-1: STube, /icon.png, $MIDLET
MIDlet-Name: STube
MIDlet-Version: $VERSION
MIDlet-Vendor: $VENDOR
MIDlet-Icon: /icon.png
MIDlet-Description: YouTube for your Nokia, with native video streaming and a built-in music player.
MIDlet-Permissions-Opt: javax.microedition.io.Connector.http, javax.microedition.io.Connector.socket
MIDlet-Jar-URL: $ARTIFACT.jar
MIDlet-Jar-Size: $SIZE
MicroEdition-Configuration: CLDC-1.1
MicroEdition-Profile: MIDP-2.0
EOF

echo "==> $JARFILE ($SIZE bytes)"
echo "==> $DIST/$ARTIFACT.jad"
