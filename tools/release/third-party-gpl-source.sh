#!/usr/bin/env bash
# DB-P14 (EV-247): build the exact corresponding source archive of GPL-3.0 runtime
# dependencies for attachment to a DriveBridge release. The pinned commit and tree
# hash are checked; the archive is produced with `git archive` from that tree.
# Usage: tools/release/third-party-gpl-source.sh OUTPUT_DIR
set -euo pipefail
out=${1:?output directory}
mkdir -p "$out"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# name|repository|commit|tree
deps=(
  "spake2-java-1.1.1|https://github.com/Flyfish233/spake2-java|809ad7aa731f475c07763b1ad2c165ae192dfb5f|6c7ed2a45eae1128b3b1147a2e66142fd0e1f829"
)
for entry in "${deps[@]}"; do
  IFS='|' read -r name repo commit tree <<<"$entry"
  git init -q "$work/$name"
  git -C "$work/$name" fetch -q --depth 1 "$repo" "$commit"
  [ "$(git -C "$work/$name" rev-parse FETCH_HEAD)" = "$commit" ] || { echo "commit mismatch for $name" >&2; exit 1; }
  [ "$(git -C "$work/$name" rev-parse 'FETCH_HEAD^{tree}')" = "$tree" ] || { echo "tree mismatch for $name" >&2; exit 1; }
  git -C "$work/$name" archive --format=zip --prefix="$name/" FETCH_HEAD > "$out/$name-source.zip"
  printf '%s %s %s\n' "$name" "$commit" "$tree" >> "$out/THIRD-PARTY-SOURCE.txt"
done
(cd "$out" && sha256sum ./*-source.zip THIRD-PARTY-SOURCE.txt | sed 's#  \./#  #' > THIRD-PARTY-SOURCE-SHA256SUMS.txt)
echo "Wrote $(ls "$out" | wc -l) files to $out"
