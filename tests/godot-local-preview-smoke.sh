#!/usr/bin/env bash
# Desktop integration smoke test: no Actions, no installed device, no Android touch/GPU claims.
set -euo pipefail
engine="${GODOT_BIN:-godot4}"
"$engine" --version | grep -E '^4\.7\.2\.'
workspace="$(mktemp -d)"
trap 'rm -rf -- "$workspace"' EXIT
project="$workspace/project"
mkdir -p "$project" "$workspace/home/"{config,cache,data}
cp "$(dirname "$0")/fixtures/godot-preview/"* "$project/"
export XDG_CONFIG_HOME="$workspace/home/config" XDG_DATA_HOME="$workspace/home/data" XDG_CACHE_HOME="$workspace/home/cache"
export GODOT_SILENCE_ROOT_WARNING=1
cat > "$project/export_presets.cfg" <<'PRESET'
[preset.0]
name="Orqen Local Preview"
platform="Android"
runnable=true
export_filter="all_resources"
include_filter="*.json,*.csv,*.txt,*.xml,*.cfg,*.ini,*.yaml,*.yml,*.bin,*.dat"
exclude_filter="*.jks,*.keystore,*.pem,*.key,.env,.env.*"
export_path=""
encrypt_pck=false
encrypt_directory=false

[preset.0.options]
architectures/arm64-v8a=true
architectures/armeabi-v7a=false
architectures/x86=false
architectures/x86_64=false
gradle_build/use_gradle_build=false
PRESET
last_hash=""
for revision in one two; do
  if [[ "$revision" == two ]]; then sed -i 's/REVISION := "one"/REVISION := "two"/' "$project/main.gd"; fi
  timeout 30 "$engine" --headless --editor --import --path "$project" > "$workspace/import-$revision.log" 2>&1
  timeout 30 "$engine" --headless --path "$project" --export-pack "Orqen Local Preview" "$project/.godot/preview.pck" > "$workspace/export-$revision.log" 2>&1
  [[ "$(head -c4 "$project/.godot/preview.pck")" == GDPC ]]
  hash="$(sha256sum "$project/.godot/preview.pck" | cut -d' ' -f1)"
  [[ "$hash" != "$last_hash" ]]
  last_hash="$hash"
  mkdir -p "$workspace/engine"
  (cd "$workspace/engine"; timeout 15 "$engine" --headless --main-pack "$project/.godot/preview.pck" -- --orqen-smoke) > "$workspace/runtime-$revision.log" 2>&1
  if grep -En '^[[:space:]]*(ERROR:|SCRIPT ERROR:)|Parse Error' "$workspace/"*-"$revision".log; then exit 1; fi
  grep -Fx "PREVIEW_FIXTURE_READY $revision" "$workspace/runtime-$revision.log"
  grep -Fx "PREVIEW_FIXTURE_SIGNAL_OK" "$workspace/runtime-$revision.log"
done
