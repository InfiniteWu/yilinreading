#!/usr/bin/env bash
# 把 yilin-grade7A/audio 下的 mp3 批量转码为 AAC-LC (.m4a)。
# 参数： [源目录] [目标目录]   默认：../yilin-grade7A/audio 与 ./audio
# 环境变量 JOBS 控制并发数（默认 8）。
set -euo pipefail

SRC="${1:-../yilin-grade7A/audio}"
DST="${2:-audio}"
JOBS="${JOBS:-8}"

[ -d "$SRC" ] || { echo "源目录不存在: $SRC" >&2; exit 1; }
command -v ffmpeg >/dev/null || { echo "需要 ffmpeg" >&2; exit 1; }
mkdir -p "$DST"

export SRC DST
find "$SRC" -type f -name '*.mp3' -print0 |
  xargs -0 -P "$JOBS" -I{} bash -c '
    src="$1"
    rel="${src#"$SRC"/}"
    out="$DST/${rel%.mp3}.m4a"
    mkdir -p "$(dirname "$out")"
    ffmpeg -nostdin -v error -y -i "$src" -ac 1 -ar 24000 -c:a aac -b:a 48k "$out"
  ' _ {}

echo "完成：$(find "$DST" -type f -name '*.m4a' | wc -l) 个 AAC 文件"
