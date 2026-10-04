#!/usr/bin/env bash
# Fake yt-dlp for offline E2E testing: emits realistic -J metadata and simulates a download.
set -euo pipefail

args=("$@")
url=""
mode="download"
outtmpl=""
fmtid=""
for i in "${!args[@]}"; do
  case "${args[$i]}" in
    --dump-single-json) mode="meta" ;;
    -f|--format) fmtid="${args[$((i+1))]}" ;;
    -o|--output) outtmpl="${args[$((i+1))]}" ;;
    http*) url="${args[$i]}" ;;
  esac
done

if [[ "$mode" == "meta" ]]; then
  cat <<'JSON'
{
  "title": "Offline Test Clip",
  "thumbnail": "https://img.example.com/thumb.jpg",
  "duration": 30,
  "formats": [
    {"format_id": "18", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "width": 640, "height": 360, "fps": 30, "filesize_approx": 3500000},
    {"format_id": "22", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "width": 1280, "height": 720, "fps": 30, "filesize_approx": 9000000},
    {"format_id": "137+140", "ext": "mp4", "vcodec": "avc1", "acodec": "none", "width": 1920, "height": 1080, "fps": 30, "filesize_approx": 20000000},
    {"format_id": "140", "ext": "m4a", "vcodec": "none", "acodec": "mp4a", "filesize_approx": 1500000}
  ]
}
JSON
  exit 0
fi

# Failure modes for negative tests (driven by URL markers).
case "$url" in
  *fake-private*) echo "ERROR: this video is private or requires login." >&2; exit 1 ;;
  *fake-404*) echo "ERROR: HTTP Error 404: Not Found" >&2; exit 1 ;;
esac

echo "[info] Extracting format ${fmtid}"
echo "[download] Destination: ${outtmpl}"

total=$((RANDOM % 400000 + 100000))
steps=6
chunk=$((total / steps))
for s in $(seq 1 $steps); do
  done_bytes=$((chunk * s))
  pct=$((done_bytes * 100 / total))
  printf '\r[download] %d%% of %.1fMiB at %.1fMiB/s ETA 00:%02d' "$pct" "$(awk "BEGIN{print $total/1048576}")" "$(awk "BEGIN{print ($s==1?3.2:$((RANDOM%5+1)).$((RANDOM%10)))}")" "$((steps - s))"
  sleep 0.15
done
printf '\n'

# Produce a real media file so ffprobe validation passes.
target="$outtmpl"
case "$fmtid" in
  *140*|audio*)
    ffmpeg -y -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=2" -c:a libmp3lame "$target" 2>/dev/null || \
    ffmpeg -y -hide_banner -loglevel error -f lavfi -i "sine=frequency=440:duration=2" "$target" ;;
  *)
    # mp4 with both streams
    if [[ "$fmtid" == *"+"* ]]; then
      vtmp="/tmp/fake-v.mp4"; atmp="/tmp/fake-a.m4a"
      ffmpeg -y -hide_banner -loglevel error -f lavfi -i testsrc=duration=2:size=320x240:rate=15 -f lavfi -i sine=frequency=440:duration=2 -map 0:v -map 1:a -c:v libx264 -preset ultrafast -c:a aac "$vtmp"
      ffmpeg -y -hide_banner -loglevel error -i "$vtmp" -c copy "$target"
      rm -f "$vtmp" "$atmp"
    else
      ffmpeg -y -hide_banner -loglevel error -f lavfi -i testsrc=duration=2:size=320x240:rate=15 -f lavfi -i sine=frequency=440:duration=2 -map 0:v -map 1:a -c:v libx264 -preset ultrafast -c:a aac "$target"
    fi
    ;;
esac
echo "[download] 100% of ${total}B done"
exit 0
