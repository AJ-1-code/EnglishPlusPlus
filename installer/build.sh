#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
WINJDK="$1"
OUT=build/dist
STAGE=build/stage
rm -rf build && mkdir -p build/classes "$STAGE/vscode" "$STAGE/icons" "$STAGE/docs" "$OUT"

javac -encoding UTF-8 --release 21 -d build/classes $(find app/src/main/java -name '*.java')
cp -r app/src/main/resources/. build/classes/
jar --create --file "$STAGE/english.jar" --main-class epp.Main -C build/classes .
jlink --module-path "$WINJDK/jmods" --add-modules java.se,jdk.compiler,jdk.zipfs,jdk.charsets \
  --strip-debug --no-man-pages --no-header-files --compress=zip-6 --output "$STAGE/runtime"

(cd vscode && zip -q -r "../$STAGE/vscode/epp-language.vsix" .)
cp icons/epp.ico "$STAGE/icons/"
cp installer/english.bat installer/path.ps1 LICENSE.md "$STAGE/"
cp docs/LANGUAGE.md docs/EXTENDING.md CHANGELOG.md "$STAGE/docs/"
cp -r app/examples "$STAGE/examples"
rm -rf "$STAGE/examples/errors"

# the moment of truth
makensis -V2 "-DSTAGE=$PWD/$STAGE" "-DOUTFILE=$PWD/$OUT/EnglishPlusPlus-Setup.exe" installer/english.nsi
echo "Built $OUT/EnglishPlusPlus-Setup.exe"
