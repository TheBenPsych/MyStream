#!/usr/bin/env bash
# Glowfin tricky-video shelf (Ben 2026-12-08, W3): makes short test clips of the kinds of files that
# break players (10-bit, AV1, HDR, styled subtitles, surround, TrueHD, two languages), so the robot can
# play each one on every pull request. Usage: tricky_clips.sh <folder> [seconds]
set -euo pipefail
OUT=${1:?folder}
SECS=${2:-25}
mkdir -p "$OUT"
cd "$OUT"
V="-f lavfi -i testsrc2=size=1280x720:rate=24:duration=$SECS"
A="-f lavfi -i sine=frequency=440:sample_rate=48000:duration=$SECS"
A6="-f lavfi -i sine=frequency=330:sample_rate=48000:duration=$SECS -filter_complex [1:a]pan=5.1|FL=c0|FR=c0|FC=c0|LFE=c0|BL=c0|BR=c0[a]"
q="-hide_banner -loglevel error -y"
mk() { echo "Making $1"; }

mk "HEVC 10-bit"
ffmpeg $q $V $A -c:v libx265 -preset ultrafast -pix_fmt yuv420p10le -x265-params log-level=error \
  -c:a aac -metadata title="Tricky HEVC 10-bit" "Tricky HEVC 10-bit (2001).mkv"

mk "H.264 10-bit (old anime files)"
ffmpeg $q $V $A -c:v libx264 -preset ultrafast -pix_fmt yuv420p10le -profile:v high10 \
  -c:a aac -metadata title="Tricky H264 10-bit" "Tricky H264 10-bit (2002).mkv"

mk "AV1"
ffmpeg $q $V $A -c:v libsvtav1 -preset 12 -pix_fmt yuv420p10le \
  -c:a libopus -metadata title="Tricky AV1" "Tricky AV1 (2003).mkv"

mk "HDR10"
ffmpeg $q $V $A -c:v libx265 -preset ultrafast -pix_fmt yuv420p10le \
  -x265-params "log-level=error:hdr10=1:colorprim=bt2020:transfer=smpte2084:colormatrix=bt2020nc:master-display=G(13250,34500)B(7500,3000)R(34000,16000)WP(15635,16450)L(10000000,1):max-cll=1000,400" \
  -color_primaries bt2020 -color_trc smpte2084 -colorspace bt2020nc \
  -c:a aac -metadata title="Tricky HDR10" "Tricky HDR10 (2004).mkv"

mk "Styled (ASS) subtitles"
cat > subs.ass <<'ASS'
[Script Info]
ScriptType: v4.00+
PlayResX: 1280
PlayResY: 720

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Arial,48,&H0000FFFF,&H000000FF,&H00000000,&H64000000,-1,0,0,0,100,100,0,0,1,3,1,2,20,20,40,1
Style: Sign,Arial,40,&H00FFFFFF,&H000000FF,&H00800000,&H64000000,0,-1,0,0,100,100,0,-8,1,2,0,8,20,20,40,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:00.50,0:00:12.00,Default,,0,0,0,,{\fad(300,300)}Styled subtitles, line one
Dialogue: 0,0:00:01.00,0:00:20.00,Sign,,0,0,0,,{\pos(640,120)\frz-8}A sign on the wall
Dialogue: 0,0:00:12.00,0:00:24.00,Default,,0,0,0,,{\i1}Line two, in italics{\i0}
ASS
ffmpeg $q $V $A -i subs.ass -map 0:v -map 1:a -map 2:s -c:v libx264 -preset ultrafast -c:a aac -c:s ass \
  -disposition:s:0 default -metadata:s:s:0 language=eng -metadata title="Tricky ASS subtitles" "Tricky ASS subtitles (2005).mkv"
rm -f subs.ass

mk "5.1 surround (AC-3)"
ffmpeg $q $V $A6 -map 0:v -map "[a]" -c:v libx264 -preset ultrafast -c:a ac3 -b:a 384k \
  -metadata title="Tricky 5.1 surround" "Tricky 5.1 surround (2006).mkv"

mk "TrueHD"
ffmpeg $q $V $A6 -map 0:v -map "[a]" -c:v libx264 -preset ultrafast -c:a truehd -strict -2 \
  -metadata title="Tricky TrueHD" "Tricky TrueHD (2007).mkv"

mk "Two languages"
ffmpeg $q $V $A -f lavfi -i "sine=frequency=880:sample_rate=48000:duration=$SECS" -map 0:v -map 1:a -map 2:a \
  -c:v libx264 -preset ultrafast -c:a aac -metadata:s:a:0 language=jpn -metadata:s:a:1 language=eng \
  -disposition:a:0 default -disposition:a:1 0 -metadata title="Tricky two languages" "Tricky two languages (2008).mkv"

ls -l
