#!/bin/bash
# Glowfin game streaming (Ben 2026-12-22 "Build it now"): Tower plays your PlayStation 2, GameCube and Wii games and
# sends the picture to your TV. This puts the streaming part on Tower and turns it on. Safe to run again any time.
#
# Run on Tower (Unraid's web page > the >_ Terminal button at the top right):
#     true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream.sh | bash ; true
# Run it again while a game is playing and it prints how hard Tower is working, for Claude.
# On and off, "Save and stop it" and the rules are on Glowfin's Server page > Game streaming.
# To take it off Tower completely (your saves stay): the same line with "| bash -s off" instead of "| bash".
#
# What it adds:
#   glowfin-stream          the streaming app (Wolf). It is given ONLY the Arc card, never the chip Jellyfin uses.
#                           It holds Tower's Docker socket, so its control is a file only the Glowfin helper can
#                           reach. Never forward its ports on the router: streaming is for home only.
#   glowfin-stream-players  never runs. It only keeps the nightly clean-up from deleting the players' 10 GB download.
#   /mnt/user/appdata/glowfin-stream, and a check every 5 minutes that brings it back after Tower restarts.
# The list of games, the rules, saving and the scripts inside a game's box: benflix_gamestream.py in the helper.
# It takes over the paired TV and the memory cards from the streaming test, and then removes the test.

APP=/mnt/user/appdata/glowfin-stream
NAME=glowfin-stream
KEEPER=glowfin-stream-players
IMAGE=ghcr.io/games-on-whales/es-de:fedora
WOLF=ghcr.io/games-on-whales/wolf:stable
RUN=/tmp/glowfin-stream               # in memory: the control file and the notes between the helper and a game
OFF=/mnt/user/appdata/benflix-skips/gamestream/off  # the helper writes this when streaming is turned off
LISTED=/mnt/user/appdata/benflix-skips/gamestream/listed
COVERS=/mnt/user/appdata/benflix-skips/gamestream/covers
SAVES=/mnt/user/Homelab/Games/saves/.glowfin-stream
TEST=/mnt/user/appdata/glowfin-stream-test
STICK=/boot/config/glowfin
CRON=/boot/config/plugins/dynamix/glowfin-stream.cron
RULES=/etc/udev/rules.d/85-wolf.rules
RAW=${RAW:-https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server}
BUILDBOT=https://buildbot.libretro.com
SHAPE=1                               # raise this when the way the streaming app is started changes
MODE=${1:-on}
PROC=${PROC:-/proc}
DRM=${DRM:-/sys/class/drm}

say() { printf '\n== %s ==\n' "$1"; }
stop() { echo "  STOPPED  $1"; [ -n "$2" ] && echo "           $2"; exit 1; }
running() { [ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null)" = true ]; }

# Unraid's drives first (2027-01-01): a folder made under /mnt/user before Unraid has mounted it lands in memory,
# Unraid then can't put the real one there, and Docker starts empty. So not before it is there.
if ! mountpoint -q /mnt/user 2>/dev/null; then
  [ "$MODE" = boot ] && exit 0
  stop "Tower's drives aren't started yet." "Start them in Unraid > Main, then run this again."
fi

# The boxes the streaming app starts: a game (Glowfin-123_...) and its sound (WolfPulseAudio...), never the app itself
game_boxes() { docker ps -a --format '{{.Names}}' | grep -E '^(Glowfin-[0-9]+_|WolfPulseAudio)'; }
game_open() { docker ps --format '{{.Names}}' | grep -qE '^Glowfin-[0-9]+_'; }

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
  box=$(docker ps --format '{{.Names}}' | grep '^Glowfin-' | head -1)
  [ -n "$box" ] || return
  a=$(mktemp); b=$(mktemp)
  thread_reading "$box" >"$a"; sleep 3; thread_reading "$box" >"$b"
  awk -F'|' -v hz="$(getconf CLK_TCK)" 'NR == FNR { was[$1] = $2; next } ($1 in was) { d = 100 * ($2 - was[$1]) / hz / 3; if (d >= 3) { sub(/^[0-9]+ /, "", $1); printf "%d%% %s\n", d, $1 } }' "$a" "$b" |
    sort -rn | head -7 | sed 's/^/  /'
  rm -f "$a" "$b"
  echo "  Fence: threads $(docker inspect -f '{{.HostConfig.CpusetCpus}}' "$box"), speed now $(cat /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq 2>/dev/null | sort -rn | head -4 | awk '{ printf "%.1f ", $1 / 1e6 }')GHz, top speed $(awk '{ printf "%.1f", $1 / 1e6 }' /sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq 2>/dev/null) GHz, power plan $(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor 2>/dev/null)"
}

# Controllers: Unraid forgets drivers and rules at every restart
let_controllers_in() {
  modprobe uinput 2>/dev/null
  modprobe uhid 2>/dev/null
  if [ -s "$APP/85-wolf.rules" ] && ! cmp -s "$APP/85-wolf.rules" "$RULES"; then
    mkdir -p "$(dirname "$RULES")"
    cp "$APP/85-wolf.rules" "$RULES"
    udevadm control --reload-rules
    udevadm trigger --subsystem-match=misc --subsystem-match=input --subsystem-match=hidraw
  fi
  [ -e /dev/uinput ] && [ -e /dev/uhid ]
}

# What the container was made for: made again when the Arc card got another number, or this script starts it differently
wanted_shape() { echo "$SHAPE $ARC $ARC_CARD"; }

make_wolf() {
  local c
  for c in $NAME $(game_boxes); do docker rm -f "$c" >/dev/null 2>&1; done
  mkdir -p "$RUN/sockets" "$RUN/box" "$APP/shaders" "$COVERS"
  chmod 777 "$RUN/box" "$APP/shaders"
  rm -f "$RUN/wolf.sock"
  # Only the Arc card is handed over. Given the whole /dev/dri folder, this app picks the first chip it sees for
  # packing the picture, which is the built-in one Jellyfin uses (its own setting for that misses Arc cards).
  docker run -d --name $NAME --network=host --restart unless-stopped --cpu-shares 512 --memory 4g \
    --label glowfin.noupdate=1 --stop-timeout 20 \
    -e WOLF_RENDER_NODE="$ARC" -e WOLF_DEFAULT_RUN_UID=99 -e WOLF_DEFAULT_RUN_GID=100 \
    -e HOST_APPS_STATE_FOLDER="$APP" -e XDG_RUNTIME_DIR="$RUN/sockets" -e WOLF_SOCKET_PATH="$RUN/wolf.sock" \
    -v "$RUN:$RUN:rw" -v "$APP:/etc/wolf:rw" -v "$APP:$APP:rw" -v "$COVERS:/covers:ro" \
    -v /var/run/docker.sock:/var/run/docker.sock:rw \
    --device "$ARC" --device "$ARC_CARD" --device /dev/uinput --device /dev/uhid \
    -v /dev/:/dev/:rw -v /run/udev:/run/udev:rw \
    --device-cgroup-rule "c 13:* rmw" \
    $WOLF >/dev/null && wanted_shape >"$APP/shape"
}

keep_players() {
  docker inspect $KEEPER >/dev/null 2>&1 || docker create --name $KEEPER --label glowfin.noupdate=1 --entrypoint true $IMAGE >/dev/null
}

# ---------- boot: every 5 minutes from Unraid's own timer. Brings streaming back after Tower restarted ----------
if [ "$MODE" = boot ]; then
  [ -f "$APP/ready" ] && [ ! -e "$OFF" ] && docker info >/dev/null 2>&1 || exit 0
  exec 9>/tmp/glowfin-stream.lock
  flock -n 9 || exit 0
  # The Arc card can get another number after a restart, and its old one can then be the chip Jellyfin uses. Docker
  # starts the streaming app by itself with the old number, so this looks even when it is running.
  find_arc
  [ -n "$ARC" ] && [ -e "$ARC_CARD" ] || exit 0
  if running $NAME && { [ "$(cat "$APP/shape" 2>/dev/null)" = "$(wanted_shape)" ] || game_open; }; then exit 0; fi
  let_controllers_in || exit 0
  docker image inspect $IMAGE >/dev/null 2>&1 && keep_players
  if [ "$(cat "$APP/shape" 2>/dev/null)" = "$(wanted_shape)" ] && docker start $NAME >/dev/null 2>&1; then exit 0; fi
  make_wolf
  exit 0
fi

# ---------- off: take it all away, except the saves ----------
if [ "$MODE" = off ]; then
  say "Taking game streaming off Tower"
  rm -f "$CRON"
  command -v update_cron >/dev/null 2>&1 && update_cron
  rm -f "$STICK/benflix-stream.sh" "$APP/ready"
  if game_open; then
    echo "  A game is open. Saving it first (half a minute)..."
    docker ps --format '{{.Names}}' | sed -n 's/^Glowfin-\([0-9]*\)_.*/\1/p' | while read -r g; do echo please >"$RUN/box/$g.close"; done
    sleep 25
  fi
  for c in $NAME $KEEPER $(game_boxes); do docker rm -f "$c" >/dev/null 2>&1 && echo "  removed  $c"; done
  docker images --format '{{.Repository}}:{{.Tag}} {{.ID}}' | grep -i 'games-on-whales' | while read -r ref id; do
    docker rmi -f "$id" >/dev/null 2>&1 && echo "  removed  $ref"
  done
  rm -rf /mnt/user/appdata/glowfin-stream && echo "  removed  its folder"
  rm -f "$RULES" && udevadm control --reload-rules 2>/dev/null
  echo
  echo "Done. Your games are untouched, and what you saved while streaming is kept in Games/saves."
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
  # shellcheck disable=SC2046
  docker stats --no-stream --format '  {{.Name}}: processor {{.CPUPerc}}, memory {{.MemUsage}}' $NAME $(game_boxes) 2>/dev/null
  say "The game's own busiest threads (3 seconds)"
  busy_threads
  say "Everything else that is busy"
  docker stats --no-stream --format '{{.CPUPerc}} {{.Name}}' 2>/dev/null | sort -rn | head -6 | sed 's/^/  /'
  say "Videos Jellyfin is converting right now"
  echo "  $(pgrep -fc 'jellyfin-ffmpeg.*-i ' 2>/dev/null)"
  say "How the picture is sent"
  picture_lines
  say "What the helper says about streaming"
  docker logs --since 6h benflix-games 2>&1 | grep 'Game streaming:' | tail -8 | sed 's/^/  /'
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

if [ "$MODE" = numbers ] || game_open; then numbers; exit 0; fi

# ---------- on ----------
say "Checking there is room"
if ! docker image inspect $IMAGE >/dev/null 2>&1; then
  ROOM=$(df -BG --output=avail "$(docker info -f '{{.DockerRootDir}}' 2>/dev/null)" 2>/dev/null | tail -1 | tr -dc 0-9)
  if [ -n "$ROOM" ] && [ "$ROOM" -lt 15 ]; then
    stop "Unraid's app space (docker.img) has only $ROOM GB free. Streaming needs about 10 GB, and every app suffers when it fills up." "Send this line to Claude."
  fi
fi
echo "  ok"

say "Finding the Arc graphics card"
find_arc
if [ -z "$ARC" ] || [ ! -e "$ARC_CARD" ]; then
  printf '%s' "$CARDS"
  stop "Couldn't find the Arc card. (Streaming never uses the chip Jellyfin uses.)" "Copy the lines above and send them to Claude."
fi
echo "  ok  Using $ARC for games"

# The test and this use the same addresses, so the test stops first (it is removed at the end, once all is copied)
if docker inspect glowfin-stream-test >/dev/null 2>&1; then
  say "Stopping the streaming test"
  for c in $(docker ps -a --format '{{.Names}}' | grep -E '^(glowfin-stream-test$|WolfES-DE|Wolf-UI|WolfPulseAudio)'); do docker rm -f "$c" >/dev/null 2>&1; done
  echo "  ok"
fi
if ! running $NAME; then
  TAKEN=$(ss -Hlntu 2>/dev/null | awk '{print $5}' | grep -oE ':(47984|47989|47999|48010|48100|48200)$' | sort -u | tr -d '\n')
  [ -n "$TAKEN" ] && stop "Another app already uses the streaming app's addresses ($TAKEN)." "Send this line to Claude."
fi

mkdir -p "$APP/cfg" "$APP/players" "$STICK"
pick_threads
echo "$CPUS" >"$APP/threads"

say "Letting game controllers through"
curl -fsSL --retry 3 https://raw.githubusercontent.com/games-on-whales/wolf/stable/85-wolf.rules -o "$APP/85-wolf.rules.new" &&
  mv "$APP/85-wolf.rules.new" "$APP/85-wolf.rules"
[ -s "$APP/85-wolf.rules" ] || stop "The controller rules didn't download." "Run the same command again in a few minutes."
let_controllers_in || stop "Tower has no /dev/uinput or /dev/uhid." "Send this line to Claude."
echo "  ok"

say "Downloading the streaming app and the players (up to 15 minutes the first time)"
for i in $WOLF ghcr.io/games-on-whales/pulseaudio:fedora $IMAGE; do
  docker image inspect "$i" >/dev/null 2>&1 || docker pull -q "$i" >/dev/null || stop "$i didn't download." "Run the same command again in a few minutes."
done
keep_players
echo "  ok"

# The test's own home folder: the paired TV, the players it used and what was saved in it
LOGS=$(find "$TEST" -path '*ES-DE/logs/es_log.txt' 2>/dev/null | head -1)
H=${LOGS%/ES-DE/logs/es_log.txt}

say "Getting the PlayStation 2 player ready"
if [ ! -x "$APP/players/pcsx2/AppRun" ]; then
  if [ "$(docker run --rm --entrypoint sh $IMAGE -c 'od -An -tx1 -j18 -N1 /Applications/pcsx2-emu.AppImage' 2>/dev/null | tr -d ' \r\n')" != 3e ]; then
    stop "PCSX2 isn't in the download, or is made for another kind of processor." "Send this line to Claude."
  fi
  # Unpacked once, so a game doesn't wait for it every time
  docker run --rm --entrypoint sh -v "$APP/players:/out" $IMAGE -c \
    'cd /out && rm -rf squashfs-root && /Applications/pcsx2-emu.AppImage --appimage-extract >/dev/null && rm -rf pcsx2 && chmod -R a+rX squashfs-root && mv squashfs-root pcsx2'
fi
if [ -x "$APP/players/pcsx2/AppRun" ]; then echo "  ok"; else echo "  ok, but it couldn't be unpacked, so PlayStation 2 games open a few seconds slower"; fi

say "Getting the GameCube and Wii player ready"
CORE=$APP/players/cores/dolphin_libretro.so
mkdir -p "$APP/players/cores" "$APP/players/system" "$APP/players/menu"
if [ ! -s "$CORE" ]; then
  # The very copy that passed the streaming test, when it is still there
  if [ -n "$H" ] && [ -s "$H/.config/retroarch/cores/dolphin_libretro.so" ]; then
    cp "$H/.config/retroarch/cores/dolphin_libretro.so" "$CORE"
  else
    TMP=$(mktemp -d)
    curl -fsSL --retry 3 "$BUILDBOT/nightly/linux/x86_64/latest/dolphin_libretro.so.zip" -o "$TMP/core.zip" && unzip -oq "$TMP/core.zip" -d "$APP/players/cores"
    rm -rf "${TMP:?}"
  fi
fi
[ -s "$CORE" ] || stop "The GameCube player didn't download." "Run the same command again in a few minutes."
unpack() { # address, folder, a file or folder it must give
  local tmp
  [ -e "$2/$3" ] && return
  tmp=$(mktemp -d)
  curl -fsSL --retry 3 "$1" -o "$tmp/a.zip" && unzip -oq "$tmp/a.zip" -d "$2"
  rm -rf "${tmp:?}"
  [ -e "$2/$3" ]
}
unpack "$BUILDBOT/assets/system/Dolphin.zip" "$APP/players/system" dolphin-emu || echo "  The GameCube extra files didn't download. Games still work."
unpack "$BUILDBOT/assets/frontend/assets.zip" "$APP/players/menu" ozone || echo "  The menu pictures didn't download. Games still work."
chmod -R a+rX "$APP/players"
echo "  ok"

CFG=$APP/cfg/config.toml
if [ ! -f "$CFG" ] && [ -f "$TEST/cfg/config.toml" ] && [ -f "$TEST/cfg/key.pem" ] && [ -f "$TEST/cfg/cert.pem" ]; then
  say "Keeping the TV you already connected"
  cp -p "$TEST/cfg/key.pem" "$TEST/cfg/cert.pem" "$APP/cfg/"
  cp -p "$TEST/cfg/config.toml" "$CFG"
  echo "  ok"
fi

say "Starting the streaming app"
if ! running $NAME || [ "$(cat "$APP/shape" 2>/dev/null)" != "$(wanted_shape)" ]; then
  if [ ! -f "$CFG" ]; then
    # The first start writes its settings file; then it gets the name the TV shows
    make_wolf
    for _ in $(seq 1 60); do [ -f "$CFG" ] && break; sleep 2; done
    sleep 3
    docker stop $NAME >/dev/null 2>&1
    [ -f "$CFG" ] || stop "It started but wrote no settings." "Send this line to Claude."
  fi
  sed -i 's/^hostname = .*/hostname = "Glowfin"/' "$CFG"
  make_wolf || stop "It didn't start." "Send the lines above to Claude."
fi
for _ in $(seq 1 30); do [ -S "$RUN/wolf.sock" ] && break; sleep 1; done
sleep 3
if ! running $NAME || [ ! -S "$RUN/wolf.sock" ]; then
  echo "  Its last lines:"
  docker logs --tail 15 $NAME 2>&1 | sed 's/^/    /'
  stop "It started and closed again." "Send the lines above to Claude."
fi
picture_lines
if docker logs $NAME 2>&1 | grep -aqE 'Software (h264|h265) encoder|Using (h264|h265) encoder: x26'; then
  docker stop $NAME >/dev/null 2>&1
  stop "It would use the processor to pack the picture, so it is switched off again." "Send the lines above to Claude."
fi
echo "  ok"

if [ -n "$H" ] && [ ! -d "$SAVES" ]; then
  say "Keeping what you saved in the streaming test"
  mkdir -p "$SAVES/from-test/ps2" "$SAVES/from-test/gc/saves"
  [ -d "$H/.config/PCSX2/memcards" ] && cp -Rp "$H/.config/PCSX2/memcards" "$SAVES/from-test/ps2/"
  for d in "$H/.config/retroarch/saves/dolphin-emu" "$H/.config/retroarch/saves"; do
    [ -d "$d/User" ] && cp -Rp "$d/User" "$SAVES/from-test/gc/saves/" && break
  done
  chown -R 99:100 "$SAVES"
  echo "  ok"
fi

say "Bringing it back by itself after Tower restarts"
if curl -fsSL --retry 3 "$RAW/benflix-stream.sh" -o "$STICK/benflix-stream.sh.new" && bash -n "$STICK/benflix-stream.sh.new" && grep -q 'glowfin-stream' "$STICK/benflix-stream.sh.new"; then
  mv "$STICK/benflix-stream.sh.new" "$STICK/benflix-stream.sh"
  mkdir -p "$(dirname "$CRON")"
  printf '# Glowfin: bring game streaming back after a restart\n*/5 * * * * /bin/bash %s boot >/dev/null 2>&1\n' "$STICK/benflix-stream.sh" >"$CRON"
  command -v update_cron >/dev/null 2>&1 && update_cron
  echo "  ok"
else
  echo "  PROBLEM  Couldn't save the check. Streaming works, but not after a restart. Run this command again later."
fi

rm -f "$OFF"
date >"$APP/ready"

say "Telling Glowfin about it"
if ! docker inspect -f '{{range .Mounts}}{{.Destination}} {{end}}' benflix-games 2>/dev/null | grep -q '/streamrun'; then
  echo "  Updating the Glowfin helper first (a few minutes)..."
  curl -fsSL --retry 3 "$RAW/benflix-games-helper-setup.sh" | bash >"$APP/helper-setup.log" 2>&1
fi
docker inspect -f '{{range .Mounts}}{{.Destination}} {{end}}' benflix-games 2>/dev/null | grep -q '/streamrun' ||
  stop "The Glowfin helper didn't update." "Send this line to Claude."
echo "  Making the list of games and their covers (a few minutes the first time)..."
# The helper writes "<when the streaming app started> <how many games>" once its list is in
LIST=""
for _ in $(seq 1 100); do
  read -r AT COUNT 2>/dev/null <"$LISTED"
  [ -n "$COUNT" ] && [ "$AT" = "$(docker inspect -f '{{.State.StartedAt}}' $NAME 2>/dev/null)" ] && LIST=$COUNT && break
  sleep 5
done
if [ -z "$LIST" ]; then
  docker logs --since 20m benflix-games 2>&1 | grep 'Game streaming:' | tail -5 | sed 's/^/    /'
  stop "The list of games isn't ready yet." "Open Glowfin > Server > Something's wrong > A game won't start > Game streaming: it says what it is waiting for."
fi
echo "  ok  $LIST games"

if [ -d "$TEST" ] && [ -s "$CFG" ] && [ -s "$APP/cfg/key.pem" ]; then
  say "Removing the streaming test"
  rm -rf /mnt/user/appdata/glowfin-stream-test /tmp/sockets
  echo "  ok"
fi

say "Game streaming is on"
cat <<EOF
  1. On the TV open the Moonlight app and pick Glowfin (it may still say Wolf).
  2. Pick any game. It opens straight away, with no menu first.
  3. Start and Select together opens the player's menu. Leaving a game always saves it, and it opens
     right where you left it.
  On, off and what is playing: Glowfin > Server > Something's wrong > A game won't start > Game streaming.
EOF
