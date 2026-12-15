#!/bin/bash
# Glowfin game streaming: a SAFE TEST on Tower (Ben 2026-12-15). It answers two questions before anything is
# built into Glowfin: how well the Arc graphics card runs PlayStation 2 and GameCube games, and how much
# button delay a TV really gets.
#
# It adds ONE streaming app (Wolf) in its own folder, tied to the Arc card and fenced into 4 processor threads.
# Nothing you already have is changed: Jellyfin, Harbor, RomM, the Glowfin helper and your game files are
# only read. It does not come back by itself after a restart of Tower.
#
# Run on Tower (Unraid's web page > the >_ Terminal button at the top right):
#   Add it, and run it a second time after step 3 on screen:
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream-test.sh | bash ; true
#   Numbers while a game is playing:
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream-test.sh | bash -s numbers ; true
#   Take it all off again:
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream-test.sh | bash -s off ; true

APP=/mnt/user/appdata/glowfin-stream-test
NAME=glowfin-stream-test
GAMES=/mnt/user/Homelab/Games
ROMS=$GAMES/roms
BIOS=$GAMES/bios
BUILDBOT=https://buildbot.libretro.com
RULES=/etc/udev/rules.d/85-wolf.rules
MODE=${1:-on}

say() { printf '\n== %s ==\n' "$1"; }

# The app containers Wolf starts for a game (WolfES-DE_..., Wolf-UI_..., WolfPulseAudio...)
game_boxes() { docker ps -a --format '{{.Names}}' | grep -E '^(Wolf|wolf-ui)' ; }

# ---------- off: take the whole test away ----------
if [ "$MODE" = off ]; then
  say "Stopping the test"
  for c in $NAME $(game_boxes); do
    docker rm -f "$c" >/dev/null 2>&1 && echo "  removed  $c"
  done
  say "Removing its downloads (frees disk space)"
  docker images --format '{{.Repository}}:{{.Tag}} {{.ID}}' | grep -i 'games-on-whales' | while read -r ref id; do
    docker rmi -f "$id" >/dev/null 2>&1 && echo "  removed  $ref"
  done
  say "Removing its folder and controller rule"
  rm -rf "$APP" && echo "  removed  $APP"
  rm -f "$RULES" && udevadm control --reload-rules 2>/dev/null
  rm -rf /tmp/sockets
  echo
  echo "Done. The streaming test is gone. Your games, saves and everything else were not touched."
  exit 0
fi

# ---------- numbers: what Tower is doing right now (run while a game is playing) ----------
if [ "$MODE" = numbers ]; then
  say "Tower right now"
  echo "  Load (1, 5, 15 minutes) on $(nproc) threads: $(cut -d' ' -f1-3 /proc/loadavg)"
  free -g | awk '/^Mem:/ {print "  Memory: " $3 " GB used of " $2 " GB"}'
  say "The game and the streaming app"
  docker stats --no-stream --format '  {{.Name}}: processor {{.CPUPerc}}, memory {{.MemUsage}}' $NAME $(game_boxes) 2>/dev/null
  say "Everything else that is busy"
  docker stats --no-stream --format '{{.CPUPerc}} {{.Name}}' 2>/dev/null | sort -rn | head -6 | sed 's/^/  /'
  say "Videos Jellyfin is converting right now"
  n=$(pgrep -fc 'jellyfin-ffmpeg|/ffmpeg .*-i file' 2>/dev/null)
  echo "  ${n:-0}"
  say "Anything Tower complained about in the last 10 minutes"
  dmesg -T 2>/dev/null | tail -400 | grep -iE 'i915|xe |gpu hang|oom|mce|hardware error' | tail -8 | sed 's/^/  /'
  echo
  echo "Copy everything above and send it to Claude."
  exit 0
fi

# ---------- on ----------
say "Finding the Arc graphics card"
ARC=""
for d in /sys/class/drm/renderD*; do
  [ -e "$d/device/vendor" ] || continue
  ven=$(cat "$d/device/vendor"); dev=$(cat "$d/device/device")
  echo "  /dev/dri/$(basename "$d"): maker $ven, model $dev"
  # Intel (0x8086) Arc A series are 0x56xx, Arc B series are 0xe2xx. The chip built into the processor is not.
  if [ "$ven" = 0x8086 ]; then case "$dev" in 0x56* | 0xe2*) ARC=/dev/dri/$(basename "$d") ;; esac; fi
done
if [ -z "$ARC" ]; then
  echo "  STOPPED  Couldn't find the Arc card, so nothing was added. (The test never uses the chip Jellyfin uses.)"
  echo "  Copy the lines above and send them to Claude."
  exit 1
fi
echo "  ok  Using $ARC for games"

say "Checking nothing else is streaming games"
for c in $(docker ps --format '{{.Names}}' | grep -i wolf | grep -v "^$NAME$"); do
  echo "  STOPPED  An older streaming app is still running ($c). Send this line to Claude."
  exit 1
done
echo "  ok"

say "Picking 4 processor threads for games"
# Two whole cores (each core is two threads). Everything else on Tower keeps the rest.
CPUS=$(cat /sys/devices/system/cpu/cpu[0-9]*/topology/thread_siblings_list 2>/dev/null | sort -u -t, -k1,1n | tail -2 | paste -sd, -)
[ -n "$CPUS" ] || CPUS=$(($(nproc) - 4))-$(($(nproc) - 1))
echo "  ok  Threads $CPUS of $(nproc)"

say "Letting game controllers through (until Tower's next restart)"
modprobe uinput 2>/dev/null
modprobe uhid 2>/dev/null
curl -fsSL https://raw.githubusercontent.com/games-on-whales/wolf/stable/85-wolf.rules -o "$RULES" &&
  udevadm control --reload-rules && udevadm trigger
if [ -e /dev/uinput ] && [ -e /dev/uhid ]; then echo "  ok"; else
  echo "  STOPPED  Tower has no /dev/uinput or /dev/uhid. Send this line to Claude."
  exit 1
fi

mkdir -p "$APP/cfg" /tmp/sockets
HOST_IP=$(ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p')

start_wolf() {
  docker rm -f $NAME >/dev/null 2>&1
  docker run -d --name $NAME --network=host --restart no --cpu-shares 512 \
    -e WOLF_RENDER_NODE="$ARC" -e WOLF_DEFAULT_RUN_UID=99 -e WOLF_DEFAULT_RUN_GID=100 \
    -e HOST_APPS_STATE_FOLDER="$APP" -e XDG_RUNTIME_DIR=/tmp/sockets \
    -v /tmp/sockets:/tmp/sockets:rw \
    -v "$APP:/etc/wolf:rw" -v "$APP:$APP:rw" \
    -v /var/run/docker.sock:/var/run/docker.sock:rw \
    --device /dev/dri/ --device /dev/uinput --device /dev/uhid \
    -v /dev/:/dev/:rw -v /run/udev:/run/udev:rw \
    --device-cgroup-rule "c 13:* rmw" \
    ghcr.io/games-on-whales/wolf:stable >/dev/null
}

CFGT=$APP/cfg/config.toml
if [ ! -f "$CFGT" ]; then
  say "Downloading and starting the streaming app (a few minutes the first time)"
  start_wolf || { echo "  STOPPED  It didn't start. Send this to Claude."; exit 1; }
  for _ in $(seq 1 60); do [ -f "$CFGT" ] && break; sleep 2; done
  if [ ! -f "$CFGT" ]; then
    echo "  STOPPED  It started but wrote no settings. Its last lines:"
    docker logs --tail 15 $NAME 2>&1 | sed 's/^/    /'
    exit 1
  fi
  sleep 3
  echo "  ok"
fi

say "Pointing it at your games and fencing it into 4 threads"
docker stop $NAME >/dev/null 2>&1
[ -f "$CFGT.first" ] || cp "$CFGT" "$CFGT.first"
cp "$CFGT" "$CFGT.bak"
docker run --rm -i -v "$APP/cfg:/cfg" -e ROMS="$ROMS" -e CPUS="$CPUS" python:3.12-alpine python - <<'PYEOF'
import os, re, tomllib
p = "/cfg/config.toml"
lines = open(p).read().split("\n")
def is_header(l):
    s = l.strip()
    return s.startswith("[[profiles.apps]]") or s.startswith("[[profiles]]") or s.startswith("[[paired_clients]]") or s.startswith("[gstreamer")
starts = [i for i, l in enumerate(lines) if l.strip().startswith("[[profiles.apps]]")]
done = 0
for s in reversed(starts):
    e = s + 1
    while e < len(lines) and not is_header(lines[e]):
        e += 1
    block = lines[s:e]
    if not any(re.match(r"\s*title\s*=\s*['\"]EmulationStation['\"]", l) for l in block):
        continue
    out, skip = [], False
    for l in block:
        if skip:
            skip = "]" not in l
            continue
        m = re.match(r"(\s*)mounts\s*=\s*\[", l)
        if m:
            out.append(f"{m.group(1)}mounts = [ '{os.environ['ROMS']}:/ROMs:ro' ]")
            skip = "]" not in l[l.index("["):]
            continue
        if '"HostConfig"' in l and "{" in l:
            out.append(l)
            pad = re.match(r"\s*", l).group(0) + "  "
            out.append(f'{pad}"CpusetCpus": "{os.environ["CPUS"]}",')
            continue
        if '"CpusetCpus"' in l:
            continue
        out.append(l)
    lines[s:e] = out
    done += 1
if not done:
    raise SystemExit("  PROBLEM  EmulationStation wasn't in the streaming app's settings")
text = "\n".join(lines)
tomllib.loads(text)
open(p, "w").write(text)
print("  ok")
PYEOF
if [ $? != 0 ]; then
  echo "  Putting its settings back as they were. Send the lines above to Claude."
  cp "$CFGT.bak" "$CFGT"
fi
start_wolf && echo "  ok  Streaming app running"

# ---------- the emulators (only once EmulationStation has been opened one time) ----------
LOG=$(find "$APP" -path '*ES-DE/logs/es_log.txt' 2>/dev/null | head -1)
if [ -n "$LOG" ]; then
  H=$(dirname "$(dirname "$(dirname "$LOG")")")
  OWNER=$(stat -c %u:%g "$H")
  RA=$H/.config/retroarch
  SYS=$RA/system
  mkdir -p "$RA/cores" "$SYS/pcsx2/bios" "$H/ES-DE/custom_systems"

  say "Downloading the PlayStation 2 and GameCube players"
  TMP=$(mktemp -d)
  for c in pcsx2 dolphin; do
    if curl -fsSL "$BUILDBOT/nightly/linux/x86_64/latest/${c}_libretro.so.zip" -o "$TMP/$c.zip" && unzip -oq "$TMP/$c.zip" -d "$RA/cores"; then
      echo "  ok  $c"
    else echo "  --  $c (download failed)"; fi
  done
  if curl -fsSL "$BUILDBOT/assets/system/Dolphin.zip" -o "$TMP/Dolphin.zip" && unzip -oq "$TMP/Dolphin.zip" -d "$SYS"; then
    echo "  ok  GameCube extra files"
  else echo "  --  GameCube extra files (download failed)"; fi
  rm -rf "$TMP"

  say "Telling it where your PlayStation 2, GameCube and Wii games are"
  cat >"$H/ES-DE/custom_systems/es_systems.xml" <<'EOF'
<?xml version="1.0"?>
<!-- Written by benflix-stream-test.sh. GameCube uses RomM's folder name (roms/ngc). -->
<systemList>
    <system>
        <name>gc</name>
        <fullname>Nintendo GameCube</fullname>
        <path>%ROMPATH%/ngc</path>
        <extension>.ciso .CISO .dol .DOL .elf .ELF .gcm .GCM .gcz .GCZ .iso .ISO .m3u .M3U .rvz .RVZ .tgc .TGC .wia .WIA</extension>
        <command label="Dolphin (RetroArch)">%EMULATOR_RETROARCH% -L %CORE_RETROARCH%/dolphin_libretro.so %ROM%</command>
        <platform>gc</platform>
        <theme>gc</theme>
    </system>
    <system>
        <name>wii</name>
        <fullname>Nintendo Wii</fullname>
        <path>%ROMPATH%/wii</path>
        <extension>.ciso .CISO .dol .DOL .elf .ELF .gcm .GCM .gcz .GCZ .iso .ISO .m3u .M3U .rvz .RVZ .wad .WAD .wbfs .WBFS .wia .WIA</extension>
        <command label="Dolphin (RetroArch)">%EMULATOR_RETROARCH% -L %CORE_RETROARCH%/dolphin_libretro.so %ROM%</command>
        <platform>wii</platform>
        <theme>wii</theme>
    </system>
    <system>
        <name>ps2</name>
        <fullname>Sony PlayStation 2</fullname>
        <path>%ROMPATH%/ps2</path>
        <extension>.bin .BIN .chd .CHD .cso .CSO .cue .CUE .elf .ELF .gz .GZ .img .IMG .iso .ISO .m3u .M3U .zso .ZSO</extension>
        <command label="LRPS2 (RetroArch)">%EMULATOR_RETROARCH% -L %CORE_RETROARCH%/pcsx2_libretro.so %ROM%</command>
        <platform>ps2</platform>
        <theme>ps2</theme>
    </system>
</systemList>
EOF
  echo "  ok"

  say "Copying the PlayStation 2 start-up file (BIOS)"
  cp -n "$BIOS"/ps2/* "$SYS/pcsx2/bios/" 2>/dev/null
  if compgen -G "$SYS/pcsx2/bios/*" >/dev/null; then echo "  ok"; else
    echo "  MISSING  PlayStation 2 games need it. Put it in \\\\TOWER\\Homelab\\Games\\bios\\ps2 and run this again."
    echo "           GameCube games work without one."
  fi

  CFG=$RA/retroarch.cfg
  touch "$CFG"
  sed -i '/^system_directory/d; /^input_joypad_driver/d' "$CFG"
  echo 'system_directory = "~/.config/retroarch/system"' >>"$CFG"
  echo 'input_joypad_driver = "sdl2"' >>"$CFG"
  chown -R "$OWNER" "$H/.config" "$H/ES-DE"

  say "Ready to test"
  cat <<EOF
On the living room TV, in the Moonlight app:
  1. Settings (the cog): turn on "Show performance stats while streaming". Set the video to 1080p, 60 FPS, HEVC.
  2. Open Wolf > Wolf UI > your profile > EmulationStation.
  3. Start a movie on another device that Tower has to convert (a phone on mobile data works well).
  4. Play one PlayStation 2 game for about ten minutes, then one GameCube game.
     To leave a game: press Start and Select together.
  5. While a game is playing, take a phone photo of the numbers in the corner of the TV, and run the
     "numbers" command (it's in the message from Claude) in this terminal.
Send Claude the photo, what the numbers command printed, and how it felt.
EOF
  exit 0
fi

say "Next: connect the TV, then run this same command once more"
cat <<EOF
  1. On the living room TV open the Moonlight app (install "Moonlight Game Streaming" from the
     app store if it isn't there). Pick "Add PC" and type: ${HOST_IP:-Tower's address}
  2. The TV shows a 4 digit PIN. In this terminal run:
       docker logs $NAME 2>&1 | grep -i pin | tail -1
     Open the link it prints in a browser on your computer (change "localhost" to ${HOST_IP:-Tower's address}),
     and type the PIN from the TV.
  3. In Moonlight open Wolf > Wolf UI > your profile > EmulationStation. Wait for it to appear
     (the first time it downloads for a few minutes behind a black screen), then press the
     Moonlight quit combo: Start + Select + L1 + R1.
  4. Run the same command again in this terminal. It adds the PlayStation 2 and GameCube players.
EOF
