#!/bin/bash
# Glowfin game streaming: a SAFE TEST on Tower (Ben 2026-12-15, checked again 2026-12-22). It answers two
# questions before anything is built into Glowfin: how well the Arc graphics card runs PlayStation 2 and
# GameCube games, and how much button delay a TV really gets.
#
# It adds ONE streaming app (Wolf) in its own folder. It is only given the Arc card, so it can't touch the chip
# Jellyfin uses, and games are fenced into 4 processor threads and 8 GB of memory. Nothing you already have is
# changed: Jellyfin, Harbor, RomM, the Glowfin helper and your game files are only read. It does not come back
# by itself after a restart of Tower.
#
# Run on Tower (Unraid's web page > the >_ Terminal button at the top right). The SAME command does every step:
# it adds the test, waits for the TV, adds the PlayStation 2 and GameCube players, and, when you run it again
# while a game is playing, prints the numbers.
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream-test.sh | bash ; true
# Take it all off again:
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream-test.sh | bash -s off ; true

APP=/mnt/user/appdata/glowfin-stream-test
NAME=glowfin-stream-test
GAMES=/mnt/user/Homelab/Games
ROMS=$GAMES/roms
BIOS=$GAMES/bios
BUILDBOT=https://buildbot.libretro.com
RULES=/etc/udev/rules.d/85-wolf.rules
MODE=${1:-on}
SPEEDS=$APP/speed        # which round of speed settings is in place
SPEED=7
READY=$APP/ready        # the PlayStation 2 and GameCube players are in place
SET=$APP/cfg/fenced     # which card, threads and menu the settings were written for
# The game menu (ES-DE), from its own maker. The copy inside the games-on-whales download can be the one for ARM
# processors, which can't start on Tower: "cannot execute binary file", and the TV stays black (2026-12-22).
MENU=$APP/esde.AppImage
MENU_URL=https://packages.es-de.org/release/3.5.0/ES-DE_x64.AppImage
MENU_MD5=f1b13e453d62ca1842c1253e20e37a0a
PROC=${PROC:-/proc}
DRM=${DRM:-/sys/class/drm}

say() { printf '\n== %s ==\n' "$1"; }

# The app containers Wolf starts for a game (WolfES-DE_..., Wolf-UI_..., WolfPulseAudio...), never Wolf itself
game_boxes() {
  docker ps -a --format '{{.Names}}|{{.Image}}' |
    awk -F'|' -v me="$NAME" '$1 != me && ($2 ~ /games-on-whales/ || $1 ~ /^Wolf/) {print $1}'
}

running() { [ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null)" = true ]; }
game_open() { docker ps --format '{{.Names}}' | grep -q '^WolfES-DE'; }

# The Arc card: ARC=/dev/dri/renderDxxx, ARC_CARD=/dev/dri/cardN, ARC_PCI=0000:03:00.0 (empty when there is none).
# Intel (0x8086) Arc A series are 0x56xx, Arc B series are 0xe2xx. The chip built into the processor is not.
find_arc() {
  ARC=""; ARC_CARD=""; ARC_PCI=""; CARDS=""
  local d ven dev c
  for d in "$DRM"/renderD*; do
    [ -e "$d/device/vendor" ] || continue
    ven=$(cat "$d/device/vendor"); dev=$(cat "$d/device/device")
    CARDS="$CARDS  /dev/dri/$(basename "$d"): maker $ven, model $dev
"
    if [ "$ven" = 0x8086 ]; then
      case "$dev" in 0x56* | 0xe2*)
        ARC=/dev/dri/$(basename "$d")
        ARC_PCI=$(basename "$(readlink -f "$d/device")")
        for c in "$d"/device/drm/card[0-9]*; do [ -e "$c" ] && ARC_CARD=/dev/dri/$(basename "$c"); done
        ;;
      esac
    fi
  done
}

# One reading of how long each graphics chip has worked, per program: "chip|program|part|parts nanoseconds"
chip_reading() {
  find "$PROC"/[0-9]*/fd -lname '/dev/dri/*' 2>/dev/null | sed 's#/fd/#/fdinfo/#' | xargs -r awk '
    FNR == 1 { pdev = ""; id = "" }
    $1 == "drm-pdev:" { pdev = $2 }
    $1 == "drm-client-id:" { id = $2 }
    $1 ~ /^drm-engine-capacity-/ { p = $1; sub(/^drm-engine-capacity-/, "", p); sub(/:$/, "", p); cap[FILENAME, p] = $2; next }
    $1 ~ /^drm-engine-/ { p = $1; sub(/^drm-engine-/, "", p); sub(/:$/, "", p); n++; f[n] = FILENAME; k[n] = pdev "|" id "|" p; part[n] = p; v[n] = $2 }
    END { for (i = 1; i <= n; i++) { c = cap[f[i], part[i]]; print k[i] "|" (c ? c : 1), v[i] } }' 2>/dev/null | sort -u -k1,1
}

# How hard each chip is working right now, over 3 seconds
chips_busy() {
  local a b t0 t1
  a=$(mktemp); b=$(mktemp)
  chip_reading >"$a"; t0=$(date +%s%N); sleep 3; chip_reading >"$b"; t1=$(date +%s%N)
  if [ ! -s "$b" ]; then echo "  Couldn't read it (nothing is using a graphics chip, or Tower doesn't share it)"; else
    awk -v arc="$ARC_PCI" -v ns=$((t1 - t0)) '
      NR == FNR { was[$1] = $2; next }
      { split($1, q, "|"); d = ($1 in was) ? $2 - was[$1] : 0; if (d < 0) d = 0; seen[q[1]] = 1; use[q[1], q[3]] += d / q[4] }
      END { for (c in seen) printf "  %s: drawing %d%%, video %d%%\n", (c == arc ? "Arc card (games)" : "Built-in chip (Jellyfin)"),
              100 * use[c, "render"] / ns, 100 * use[c, "video"] / ns }' "$a" "$b" | sort
  fi
  rm -f "$a" "$b"
}

# 4 threads for games, each on its own core: a PlayStation 2 game has 3 or 4 busy threads, and two of them on one
# core slow each other down. Everything else on Tower may still use all 12.
pick_threads() {
  CPUS=$(cat /sys/devices/system/cpu/cpu[0-9]*/topology/thread_siblings_list 2>/dev/null | sed 's/[,-].*//' | sort -un | tail -4 | paste -sd, -)
  [ -n "$CPUS" ] || CPUS=$(($(nproc) - 4))-$(($(nproc) - 1))
}

# Work done so far by every thread of the game box: "id name|ticks", then by each processor thread games may use
thread_reading() {
  local p
  for p in $(docker top "$1" -eo pid 2>/dev/null | grep -E '^ *[0-9]+$'); do cat "$PROC/$p"/task/*/stat 2>/dev/null; done |
    awk '{ id = $1; a = index($0, "("); b = match($0, /\) [A-Za-z] /); n = substr($0, a + 1, b - a - 1); split(substr($0, b + 2), f, " "); print id " " n "|" f[12] + f[13] }'
}

# What holds a game back: a thread near 100% can't go any faster, whatever else is free
busy_threads() {
  local a b box
  box=$(docker ps --format '{{.Names}}' | grep '^WolfES-DE' | head -1)
  [ -n "$box" ] || return
  a=$(mktemp); b=$(mktemp)
  thread_reading "$box" >"$a"; sleep 3; thread_reading "$box" >"$b"
  awk -F'|' -v hz="$(getconf CLK_TCK)" 'NR == FNR { was[$1] = $2; next } ($1 in was) { d = 100 * ($2 - was[$1]) / hz / 3; if (d >= 3) { sub(/^[0-9]+ /, "", $1); printf "%d%% %s\n", d, $1 } }' "$a" "$b" |
    sort -rn | head -7 | sed 's/^/  /'
  rm -f "$a" "$b"
  echo "  Fence: threads $(docker inspect -f '{{.HostConfig.CpusetCpus}}' "$box"), speed now $(cat /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq 2>/dev/null | sort -rn | head -4 | awk '{ printf "%.1f ", $1 / 1e6 }')GHz, top speed $(awk '{ printf "%.1f", $1 / 1e6 }' /sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq 2>/dev/null) GHz, power plan $(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor 2>/dev/null)"
}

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
numbers() {
  find_arc
  say "Tower right now"
  echo "  Load (1, 5, 15 minutes) on $(nproc) threads: $(cut -d' ' -f1-3 /proc/loadavg)"
  free -g | awk '/^Mem:/ {print "  Memory: " $3 " GB used of " $2 " GB"}'
  say "Graphics chips (3 seconds)"
  chips_busy
  say "The game and the streaming app"
  docker stats --no-stream --format '  {{.Name}}: processor {{.CPUPerc}}, memory {{.MemUsage}}' $NAME $(game_boxes) 2>/dev/null
  say "The game's own busiest threads (3 seconds)"
  busy_threads
  say "Everything else that is busy"
  docker stats --no-stream --format '{{.CPUPerc}} {{.Name}}' 2>/dev/null | sort -rn | head -6 | sed 's/^/  /'
  say "Videos Jellyfin is converting right now"
  echo "  $(pgrep -fc 'jellyfin-ffmpeg.*-i ' 2>/dev/null)"
  say "How the picture is sent"
  picture_lines
  say "The newest things Tower complained about (if any)"
  dmesg -T 2>/dev/null | tail -400 | grep -iE 'gpu hang|guc|oom|out of memory|mce:|hardware error|aer:' | tail -8 | sed 's/^/  /'
  echo
  echo "Copy everything above and send it to Claude."
}

# Which chip and format the streaming app chose, from its own log
picture_lines() {
  docker logs $NAME 2>&1 | sed 's/\x1b\[[0-9;]*m//g' | grep -aE 'Using (h264|h265) encoder|using va.* encoder|pipeline on|Software .* encoder' |
    sed 's/.*| *//' | sort -u | sed 's/^/  /'
}

if [ "$MODE" = numbers ]; then numbers; exit 0; fi

# ---------- on ----------
# Everything is in place and a game is open: this run is for the numbers
if [ -f "$READY" ] && game_open; then
  numbers
  [ "$(cat "$SPEEDS" 2>/dev/null)" = "$SPEED" ] && exit 0
  say "There are newer settings to try, so the game closes now"
fi

stop() { echo "  STOPPED  $1"; [ -n "$2" ] && echo "           $2"; echo "  Nothing was added or changed."; exit 1; }

say "Checking this is a good moment"
H24=$(date +%-H)
if [ "$H24" -ge 1 ] && [ "$H24" -lt 8 ]; then
  stop "The video shrinker uses the Arc card from 1 to 8 AM, so the test would be slow and unfair." "Run this again between 8 AM and midnight."
fi
RESYNC=$(sed -n 's/^mdResyncPos="\{0,1\}\([0-9]*\).*/\1/p' /var/local/emhttp/var.ini 2>/dev/null)
if [ -n "$RESYNC" ] && [ "$RESYNC" != 0 ]; then
  stop "Unraid is checking the drives (a parity check), which slows everything down." "Run this again when it has finished."
fi
if ! docker image inspect ghcr.io/games-on-whales/es-de:fedora >/dev/null 2>&1; then
  ROOM=$(df -BG --output=avail "$(docker info -f '{{.DockerRootDir}}' 2>/dev/null)" 2>/dev/null | tail -1 | tr -dc 0-9)
  if [ -n "$ROOM" ] && [ "$ROOM" -lt 15 ]; then
    stop "Unraid's app space (docker.img) has only $ROOM GB free. The test needs about 10 GB, and every app suffers when it fills up." "Send this line to Claude."
  fi
fi
echo "  ok"

say "Finding the Arc graphics card"
find_arc
printf '%s' "$CARDS"
if [ -z "$ARC" ] || [ ! -e "$ARC_CARD" ]; then
  stop "Couldn't find the Arc card. (The test never uses the chip Jellyfin uses.)" "Copy the lines above and send them to Claude."
fi
echo "  ok  Using $ARC for games"

say "Checking nothing else is streaming games"
OLD=$(docker ps --format '{{.Names}}' | grep -i '^wolf$' | head -1)
[ -n "$OLD" ] && stop "An older streaming app is still running ($OLD)." "Send this line to Claude."
if ! running $NAME; then
  TAKEN=$(ss -Hlntu 2>/dev/null | awk '{print $5}' | grep -oE ':(47984|47989|47999|48010|48100|48200)$' | sort -u | tr -d '\n')
  [ -n "$TAKEN" ] && stop "Another app already uses the streaming app's addresses ($TAKEN)." "Send this line to Claude."
fi
echo "  ok"

say "Picking 4 processor threads for games"
pick_threads
echo "  ok  Threads $CPUS of $(nproc)"

say "Letting game controllers through (until Tower's next restart)"
modprobe uinput 2>/dev/null
modprobe uhid 2>/dev/null
curl -fsSL https://raw.githubusercontent.com/games-on-whales/wolf/stable/85-wolf.rules -o "$RULES" &&
  udevadm control --reload-rules && udevadm trigger --subsystem-match=misc --subsystem-match=input --subsystem-match=hidraw
if [ -e /dev/uinput ] && [ -e /dev/uhid ]; then echo "  ok"; else
  echo "  STOPPED  Tower has no /dev/uinput or /dev/uhid. Send this line to Claude."
  exit 1
fi

mkdir -p "$APP/cfg" /tmp/sockets
HOST_IP=$(ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p')
[ -n "$HOST_IP" ] || HOST_IP=192.168.1.105

start_wolf() {
  local c
  # The boxes an earlier start left open go too: the TV has to open them fresh
  for c in $NAME $(game_boxes | grep '^Wolf'); do docker rm -f "$c" >/dev/null 2>&1; done
  # Only the Arc card is handed over. Given the whole /dev/dri folder, this app picks the first chip it sees for
  # packing the picture, which is the built-in one Jellyfin uses (its own setting for that misses Arc cards).
  docker run -d --name $NAME --network=host --restart no --cpu-shares 512 --memory 4g \
    -e WOLF_RENDER_NODE="$ARC" -e WOLF_DEFAULT_RUN_UID=99 -e WOLF_DEFAULT_RUN_GID=100 \
    -e HOST_APPS_STATE_FOLDER="$APP" -e XDG_RUNTIME_DIR=/tmp/sockets \
    -v /tmp/sockets:/tmp/sockets:rw \
    -v "$APP:/etc/wolf:rw" -v "$APP:$APP:rw" \
    -v /var/run/docker.sock:/var/run/docker.sock:rw \
    --device "$ARC" --device "$ARC_CARD" --device /dev/uinput --device /dev/uhid \
    -v /dev/:/dev/:rw -v /run/udev:/run/udev:rw \
    --device-cgroup-rule "c 13:* rmw" \
    ghcr.io/games-on-whales/wolf:stable >/dev/null
}

say "Getting the game menu"
menu_ok() { [ "$(md5sum "$MENU" 2>/dev/null | cut -d' ' -f1)" = "$MENU_MD5" ]; }
if ! menu_ok; then
  curl -fL --retry 3 -# -o "$MENU" "$MENU_URL"
  if ! menu_ok; then
    rm -f "$MENU"
    echo "  STOPPED  The game menu didn't download properly. Run the same command again in a few minutes."
    exit 1
  fi
fi
chmod 755 "$MENU"
echo "  ok"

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

if running $NAME && [ "$(cat "$SET" 2>/dev/null)" = "$ARC $CPUS $MENU_MD5" ]; then
  say "The streaming app is already running"
  echo "  ok"
else
  say "Pointing it at your games and fencing it into 4 threads"
  docker stop $NAME >/dev/null 2>&1
  [ -f "$CFGT.first" ] || cp "$CFGT" "$CFGT.first"
  cp "$CFGT" "$CFGT.bak"
  docker run --rm -i -v "$APP/cfg:/cfg" -e ROMS="$ROMS" -e CPUS="$CPUS" -e MENU="$MENU" python:3.12-alpine python - <<'PYEOF'
import json, os, re, tomllib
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
            out.append(f"{m.group(1)}mounts = [ '{os.environ['ROMS']}:/ROMs:ro', '{os.environ['MENU']}:/Applications/esde.AppImage:ro' ]")
            skip = "]" not in l[l.index("["):]
            continue
        if '"HostConfig"' in l and "{" in l:
            out.append(l)
            pad = re.match(r"\s*", l).group(0) + "  "
            out.append(f'{pad}"CpusetCpus": "{os.environ["CPUS"]}",')
            out.append(f'{pad}"Memory": 8589934592,')
            continue
        if '"CpusetCpus"' in l or '"Memory":' in l:
            continue
        out.append(l)
    lines[s:e] = out
    done += 1
if not done:
    raise SystemExit("  PROBLEM  EmulationStation wasn't in the streaming app's settings")
text = "\n".join(lines)
# Read it back: every EmulationStation must have the games, the menu and the fence
for prof in tomllib.loads(text)["profiles"]:
    for app in prof.get("apps", []):
        if app.get("title") != "EmulationStation":
            continue
        run = app["runner"]
        fence = json.loads(run["base_create_json"])["HostConfig"]
        if len(run["mounts"]) != 2 or fence.get("CpusetCpus") != os.environ["CPUS"] or fence.get("Memory") != 8589934592:
            raise SystemExit("  PROBLEM  EmulationStation's settings didn't take")
open(p, "w").write(text)
print("  ok")
PYEOF
  if [ $? != 0 ]; then
    cp "$CFGT.bak" "$CFGT"
    echo "  STOPPED  Its settings are back as they were and it is switched off. Send the lines above to Claude."
    exit 1
  fi
  start_wolf || { echo "  STOPPED  It didn't start. Send this to Claude."; exit 1; }
  sleep 8
  if ! running $NAME; then
    echo "  STOPPED  It started and closed again. Its last lines:"
    docker logs --tail 15 $NAME 2>&1 | sed 's/^/    /'
    exit 1
  fi
  echo "$ARC $CPUS $MENU_MD5" >"$SET"
  echo "  ok  Streaming app running"
fi

say "Checking the Arc card packs the picture (not the processor)"
picture_lines
if docker logs $NAME 2>&1 | grep -aqE 'Software (h264|h265) encoder|Using (h264|h265) encoder: x26'; then
  docker stop $NAME >/dev/null 2>&1
  echo "  STOPPED  It would use the processor for that, so the test is switched off. Send the lines above to Claude."
  exit 1
fi

# EmulationStation writes this file the first time it opens on the TV
es_log() { find "$APP" -path '*ES-DE/logs/es_log.txt' 2>/dev/null | head -1; }

if [ -z "$(es_log)" ]; then
  say "Now the TV (leave this window open, it carries on by itself)"
  cat <<EOF
  You need a game controller connected to the TV.
  1. On the living room TV open the Moonlight app (install "Moonlight Game Streaming" from the
     app store if it isn't there). First time only: pick "Add PC" and type: $HOST_IP
  2. Pick the PC in Moonlight. The first time, the TV shows a 4 digit PIN, and a link shows up here.
     Open that link on your computer and type the PIN.
  3. In Moonlight open Wolf UI > your profile > EmulationStation. The first time it downloads for a few
     minutes behind a black screen. Leave it open: the TV drops back to a menu when this window is done.

  Waiting for the TV (up to 30 minutes)...
EOF
  # Its log holds some non-text bytes, so grep needs -a. Links older than 3 minutes are
  # from an earlier try: only fresh ones are shown, once each
  links() { docker logs --since 3m $NAME 2>&1 | grep -aoE '/pin/#[0-9A-Fa-f]+' | sort -u; }
  SEEN=""
  OPENED=""
  for i in $(seq 1 360); do
    for LINK in $(links); do
      case "$SEEN" in *"$LINK"*) continue ;; esac
      SEEN="$SEEN $LINK"
      echo "  Open this and type the PIN from the TV:  http://$HOST_IP:47989$LINK"
    done
    [ -n "$(es_log)" ] && break
    if [ -z "$OPENED" ] && game_open; then
      OPENED=$i
      echo "  EmulationStation is starting on the TV. A black screen for a few minutes is normal..."
    elif [ -n "$OPENED" ] && [ "$i" -eq $((OPENED + 60)) ]; then
      echo "  PROBLEM  It is still not up after 5 minutes. Send these lines to Claude:"
      for c in $(docker ps --format '{{.Names}}' | grep '^WolfES-DE'); do docker logs --tail 40 "$c" 2>&1 | tr -d '\000' | sed 's/^/    /'; done
    fi
    running $NAME || { echo "  STOPPED  The streaming app closed. Its last lines:"; docker logs --tail 15 $NAME 2>&1 | sed 's/^/    /'; exit 1; }
    sleep 5
  done
  if [ -z "$(es_log)" ]; then
    echo "  The TV hasn't opened EmulationStation yet. Run the same command again when you're ready."
    exit 0
  fi
  echo "  ok  EmulationStation opened on the TV"
  sleep 20
  # The other programs in that download, made for the wrong kind of processor (3e = the kind Tower has)?
  for c in $(docker ps --format '{{.Names}}' | grep '^WolfES-DE'); do
    docker exec "$c" sh -c 'for f in /Applications/*.AppImage; do echo "$(od -An -tx1 -j18 -N1 "$f" | tr -d " ") $f"; done' 2>/dev/null |
      awk '$1 != "3e" { sub(".*/", "", $2); print "  PROBLEM  " $2 " is made for another kind of processor. Send this line to Claude." }'
  done
fi

# ---------- the emulators (only once EmulationStation has been opened one time) ----------
H=$(dirname "$(dirname "$(dirname "$(es_log)")")")
OWNER=$(stat -c %u:%g "$H")
RA=$H/.config/retroarch
SYS=$RA/system
if [ ! -f "$READY" ]; then
  # Close EmulationStation, so it reads the new settings the next time it opens
  for c in $(game_boxes); do docker rm -f "$c" >/dev/null 2>&1; done
  mkdir -p "$RA/cores" "$SYS/pcsx2/bios" "$H/ES-DE/custom_systems"

  say "Downloading the PlayStation 2 and GameCube players"
  TMP=$(mktemp -d)
  MISSED=""
  for c in pcsx2 dolphin; do
    if curl -fsSL "$BUILDBOT/nightly/linux/x86_64/latest/${c}_libretro.so.zip" -o "$TMP/$c.zip" && unzip -oq "$TMP/$c.zip" -d "$RA/cores"; then
      echo "  ok  $c"
    else echo "  --  $c (download failed)"; MISSED=1; fi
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

  CFG=$RA/retroarch.cfg
  touch "$CFG"
  sed -i '/^system_directory/d; /^input_joypad_driver/d' "$CFG"
  echo 'system_directory = "~/.config/retroarch/system"' >>"$CFG"
  echo 'input_joypad_driver = "sdl2"' >>"$CFG"
  chown -R "$OWNER" "$H/.config" "$H/ES-DE"
  for c in ps2 ngc wii; do echo "  $c: $(find "$ROMS/$c" -maxdepth 2 -type f 2>/dev/null | wc -l) game files found"; done
  if [ -n "$MISSED" ]; then
    echo "  STOPPED  A player didn't download. Run the same command again in a few minutes."
    exit 1
  fi
  touch "$READY"
fi

# Change one line in a settings file: ini FILE SECTION KEY VALUE
ini() {
  awk -v s="[$2]" -v k="$3" -v v="$4" '
    function put() { if (here && !done) { print k " = " v; done = 1 } }
    /^\[/ { put(); here = ($0 == s) }
    here && index($0, k " =") == 1 { put(); next }
    { print }
    END { if (!done) { if (!here) print s; print k " = " v } }' "$1" >"$1.new" && mv "$1.new" "$1"
}

use_pcsx2() {
  local img=ghcr.io/games-on-whales/es-de:fedora app=/Applications/pcsx2-emu.AppImage conf=$H/.config/PCSX2/inis/PCSX2.ini
  local xml=$H/ES-DE/custom_systems/es_systems.xml bios
  if [ "$(docker run --rm --entrypoint sh $img -c "od -An -tx1 -j18 -N1 $app" 2>/dev/null | tr -d ' \r\n')" != 3e ]; then
    echo "  STOPPED  PCSX2 isn't in the download, or is made for another kind of processor. Send this line to Claude."
    return 1
  fi
  mkdir -p "$(dirname "$conf")" "$H/bioses"
  [ -s "$conf" ] || docker run --rm --entrypoint cat $img /cfg/pcsx2/PCSX2.ini >"$conf"
  cp -n "$BIOS"/ps2/* "$H/bioses/" 2>/dev/null
  # A PlayStation 2 start-up file is 4 MB. A US one first (model numbers ending in 1 or 2), else any
  bios=$(find "$H/bioses" -maxdepth 1 -type f -size +3900k -size -4200k -printf '%f\n' | sort |
    awk 'tolower($0) ~ /usa|[-_ ]us|[0-9]000[12]|[0-9]001[12]|39001|70012|77001|90001/ { print "0 " $0; next } { print "1 " $0 }' | sort -s -k1,1n | head -1 | cut -d' ' -f2-)
  if [ -z "$bios" ]; then
    echo "  STOPPED  No PlayStation 2 start-up file (BIOS) of 4 MB found in $BIOS/ps2. Send this line to Claude."
    return 1
  fi
  ini "$conf" Folders Bios ../../bioses
  ini "$conf" Filenames BIOS "$bios"
  ini "$conf" UI ConfirmShutdown false
  ini "$conf" AutoUpdater CheckAtStartup false
  ini "$conf" EmuCore/Speedhacks vuThread true
  # Button delay: PCSX2 keeps up to 2 finished pictures waiting (its own "Optimal frame pacing" switch is 0)
  ini "$conf" EmuCore/GS VsyncQueueSize 0
  ini "$conf" EmuCore/GS OsdShowFPS true
  ini "$conf" EmuCore/GS OsdShowSpeed true
  ini "$conf" EmuCore/GS OsdShowCPU true
  ini "$conf" EmuCore/GS OsdScale 150
  ini "$conf" Hotkeys OpenPauseMenu "SDL-0/Back & SDL-0/Start"
  # The first player named for a console is the one that opens
  grep -q "$app" "$xml" ||
    sed -i "s#^\( *\)<command label=\"LRPS2 (RetroArch)\">#\1<command label=\"PCSX2\">$app --appimage-extract-and-run -batch -fullscreen %ROM%</command>\n&#" "$xml"
  chown -R "$OWNER" "$H/bioses" "$H/.config" "$H/ES-DE"
  echo "  ok  PlayStation 2 games open in PCSX2 (start-up file $bios)"
}

# Round 2 (2026-12-22): Call of Duty 2 was choppy in play at about 200% processor, with the Arc card only at 6%.
if [ "$(cat "$SPEEDS" 2>/dev/null)" != "$SPEED" ]; then
  say "New settings for PlayStation 2 games"
  for c in $(game_boxes | grep '^WolfES-DE'); do docker rm -f "$c" >/dev/null 2>&1; done
  OPTS=$(grep -ls '^pcsx2_' "$RA"/config/*/*.opt 2>/dev/null | head -1)
  [ -n "$OPTS" ] || OPTS=$RA/config/LRPS2/LRPS2.opt
  mkdir -p "$(dirname "$OPTS")"
  touch "$OPTS"
  opt() { sed -i "/^$1 = /d" "$OPTS"; echo "$1 = \"$2\"" >>"$OPTS"; }
  # Rounds 2 to 5 (2026-12-22): paraLLEl-GS, Auto and Software (SW) all left Clock Tower 3 with lines and flickering
  # dots at a steady 60 FPS. PCSX2 had the same fault in that game and fixed it (its issue 9924, change 12509).
  opt pcsx2_mtvu enabled
  opt pcsx2_renderer Auto
  opt pcsx2_deinterlace_mode Automatic
  # Round 6: PlayStation 2 games open in PCSX2 itself, which is already in the download with its controls set up
  use_pcsx2 || exit 1
  CFG=$RA/retroarch.cfg
  sed -i '/^fps_show/d; /^video_max_swapchain_images/d; /^video_frame_delay_auto/d; /^video_hard_sync /d' "$CFG"
  echo 'fps_show = "true"' >>"$CFG"
  # Round 7 (2026-12-22, Ben: "a bit delayed"): no waiting pictures in the GameCube player either, and the screen
  # inside the game box (sway) passes a picture on just before it is sent, instead of one picture later.
  printf '%s\n' 'video_max_swapchain_images = "2"' 'video_frame_delay_auto = "true"' 'video_hard_sync = "true"' >>"$CFG"
  mkdir -p "$H/.config/sway"
  echo 'output * max_render_time 4' >"$H/.config/sway/custom-cfg"
  echo "  ok  Frames per second show on the TV"
  chown -R "$OWNER" "$H/.config"
  echo "$SPEED" >"$SPEEDS"
fi

# On every run, so a BIOS added later is picked up
say "PlayStation 2 start-up file (BIOS)"
cp -n "$BIOS"/ps2/* "$SYS/pcsx2/bios/" 2>/dev/null
chown -R "$OWNER" "$SYS/pcsx2"
if compgen -G "$SYS/pcsx2/bios/*" >/dev/null; then echo "  ok"; else
  echo "  MISSING  PlayStation 2 games need it. Put it in \\\\TOWER\\Homelab\\Games\\bios\\ps2 and run this again."
  echo "           GameCube games work without one."
fi

say "Ready to test"
cat <<EOF
On the living room TV, in the Moonlight app:
  1. Settings (the cog): turn on "Show performance stats while streaming". Set the video to 1080p, 60 FPS, HEVC.
  2. Open Wolf UI > your profile > EmulationStation, and play a PlayStation 2 game for about ten minutes.
  3. While it is playing, start a movie on another device that Tower has to convert (a phone on mobile data works well),
     take a phone photo of the numbers in the corner of the TV, and run THIS SAME COMMAND again here. It prints
     Tower's numbers. (The PlayStation 2's own full speed is 100%: 60 frames a second in the US, 50 in Europe.)
  4. Do the same with one GameCube game. To leave a game: press Start and Select together, then pick close or quit.
Send Claude the photos, what the command printed, and how it felt.
EOF
