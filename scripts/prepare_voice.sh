#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
MODEL=app/src/main/assets/voice-es.zip
SHA=09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f
mkdir -p "$(dirname "$MODEL")"
if ! [ -f "$MODEL" ] || ! echo "$SHA  $MODEL" | sha256sum -c --status; then
  rm -f "$MODEL.part"
  if ! curl -fL --retry 1 --max-time 120 https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip -o "$MODEL.part"; then
    curl -fL --retry 1 --max-time 120 https://github.com/BartekReterski/VoskModels/releases/download/v1/vosk-model-small-es-0.42.zip -o "$MODEL.part"
  fi
  echo "$SHA  $MODEL.part" | sha256sum -c
  mv "$MODEL.part" "$MODEL"
fi
unzip -tq "$MODEL" >/dev/null
