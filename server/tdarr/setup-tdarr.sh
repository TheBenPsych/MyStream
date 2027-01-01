#!/bin/bash
# Benflix: installs Tdarr on Tower and sets it up to shrink big videos by itself (Ben's picks, 2026-11-16).
#   - Only the anime folders for now (every folder in Media with "anime" in its name)
#   - Re-encodes to HEVC on the Intel Arc card (Quick Sync), so every TV and phone can still play it
#   - Size goals (Ben 2026-11-22): episodes 400-800 MB, movies 800 MB-1.5 GB. Files already in the goal
#     or smaller are left alone; bigger ones aim near the top of the goal, with safety floors
#   - Keeps English + the original language for sound (anime keeps Japanese) and English subtitles
#   - Works 1 AM to 8 AM, and doesn't start anything new while someone is watching Benflix
#   - Keeps the original in a backup folder for 3 days, and only replaces a file when the new one
#     is clearly smaller, the same length and still has its video and sound
# Safe to run again: it refreshes everything from GitHub. Tower also re-runs it by itself (hourly check)
# when any of these files change on GitHub, so Ben never needs to paste this again after the first time.
#
# Web page: http://<Tower>:8265   Shrink log: /mnt/user/Homelab/tdarr-backup/shrink-log.txt
set -u

# ---- Ben's settings (change here, Tower picks it up within the hour) ----
# Size goals (Ben 2026-11-22, picks on the "Shrinker size goals" page): files at or under the top of the
# goal are left alone; bigger ones aim inside it. Safety checks always win over the goal:
EPISODE_MIN_MB=400  # episodes: goal 400 to 800 MB
EPISODE_MAX_MB=800
MOVIE_MIN_MB=800    # movies: goal 800 MB to 1.5 GB
MOVIE_MAX_MB=1500
AIM=top             # where in the goal to aim: top (best picture), middle, bottom
FLOOR_MB_MIN=12     # picture floor: never under about this many MB a minute for 1080p (720p 60%, SD 40%)
HEVC_MAX_CUT=50     # files that are already HEVC lose at most this % (squeezing twice looks blocky)
PICTURE_CHECK=true  # compare a few short clips after shrinking; keep the original if it looks worse
DOWNLOAD_SIZES=good # Sonarr/Radarr prefer good-quality copies (about 3 GB an episode, 8 GB a movie)
RULES_VERSION=2     # bump when the shrink rules change, so files skipped before are looked at again
BACKUP_DAYS=3
NIGHT_START=1       # 1 AM
NIGHT_END=8         # 8 AM
FOLDER_MATCH=""     # which Media folders: empty = every folder with videos in it (was "anime" for the test)
# Folders never touched, even if a video is inside (Ben 2026-11-21: "go ahead with the rest" after the anime test)
FOLDER_SKIP='music|audio|book|manga|comic|podcast|game|roms|photo|picture|download|torrent|trailer|backup|recording'
MIN_FREE_GB=300     # stop starting new files while the backup folder's disk has less free than this
SETUP_VERSION=3     # bump when the container itself needs re-making (3: memory limit 4 -> 8 GB, 2026-11-26)

# ---- Where things are ----
MEDIA=${TDARR_MEDIA:-/mnt/user/Homelab/Media}
APP=${TDARR_APP:-/mnt/user/appdata/tdarr}
BACKUP=${TDARR_BACKUP:-/mnt/user/Homelab/tdarr-backup}
CACHE=${TDARR_CACHE:-/mnt/user/appdata/tdarr/cache}
RAW=${TDARR_RAW:-https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/tdarr}
ENCODER=${TDARR_ENCODER:-qsv}
IMAGE=haveagitgat/tdarr:latest
TRIM_LANGUAGES=true # keep only English + the original language for sound, English subtitles
FOLDERS_OFF=""      # folders Ben switched off in Harbor, separated by |

# Unraid's drives first (2027-01-01): a folder made under /mnt/user before Unraid has mounted it lands in memory,
# Unraid then can't put the real one there, and Docker starts empty. The hourly check runs this too.
case "$APP $BACKUP $CACHE $MEDIA" in */mnt/user/*)
  mountpoint -q /mnt/user 2>/dev/null || { echo "  PROBLEM  Tower's drives aren't started yet. Start them in Unraid > Main, then run this again."; exit 1; } ;;
esac

# Harbor's Shrinker page saves Ben's changes here; they win over the defaults above (2026-11-22).
# Read line by line and checked, never run, so a bad line can't do anything.
SETTINGS_FILE="$APP/harbor/settings.env"
num_in() { [[ "$1" =~ ^[0-9]+$ ]] && [ "$1" -ge "$2" ] && [ "$1" -le "$3" ]; }
if [ -f "$SETTINGS_FILE" ]; then
  while IFS='=' read -r k v; do
    v=${v%$'\r'}
    case "$k" in
      NIGHT_START | NIGHT_END) num_in "$v" 0 23 && printf -v "$k" '%s' "$v" ;;
      EPISODE_MIN_MB | EPISODE_MAX_MB) num_in "$v" 100 20000 && printf -v "$k" '%s' "$v" ;;
      MOVIE_MIN_MB | MOVIE_MAX_MB) num_in "$v" 100 50000 && printf -v "$k" '%s' "$v" ;;
      AIM) case "$v" in top | middle | bottom) AIM=$v ;; esac ;;
      FLOOR_MB_MIN) num_in "$v" 4 40 && FLOOR_MB_MIN=$v ;;
      HEVC_MAX_CUT) num_in "$v" 0 80 && HEVC_MAX_CUT=$v ;;
      PICTURE_CHECK) [ "$v" = true ] || [ "$v" = false ] && PICTURE_CHECK=$v ;;
      DOWNLOAD_SIZES) case "$v" in good | small | same) DOWNLOAD_SIZES=$v ;; esac ;;
      BACKUP_DAYS) num_in "$v" 1 14 && BACKUP_DAYS=$v ;;
      MIN_FREE_GB) num_in "$v" 0 5000 && MIN_FREE_GB=$v ;;
      TRIM_LANGUAGES) [ "$v" = true ] || [ "$v" = false ] && TRIM_LANGUAGES=$v ;;
      FOLDERS_OFF) [[ "$v" =~ ^[][A-Za-z0-9\ _.,\'\(\)\&\!+|-]*$ ]] && FOLDERS_OFF=$v ;;
    esac
  done <"$SETTINGS_FILE"
fi
[ "$NIGHT_START" = "$NIGHT_END" ] && NIGHT_END=$(((NIGHT_START + 7) % 24))
[ "$EPISODE_MIN_MB" -lt "$EPISODE_MAX_MB" ] || EPISODE_MIN_MB=$((EPISODE_MAX_MB / 2))
[ "$MOVIE_MIN_MB" -lt "$MOVIE_MAX_MB" ] || MOVIE_MIN_MB=$((MOVIE_MAX_MB / 2))
night_hour() { # is hour $1 inside the working hours? (they may run past midnight, e.g. 22 to 6)
  if [ "$NIGHT_START" -lt "$NIGHT_END" ]; then [ "$1" -ge "$NIGHT_START" ] && [ "$1" -lt "$NIGHT_END" ]
  else [ "$1" -ge "$NIGHT_START" ] || [ "$1" -lt "$NIGHT_END" ]; fi
}
hour_word() { # 1 -> "1 AM", 13 -> "1 PM", 0 -> "midnight"
  local h=$1
  if [ "$h" -eq 0 ]; then echo "midnight"; elif [ "$h" -eq 12 ]; then echo "noon"
  elif [ "$h" -lt 12 ]; then echo "$h AM"; else echo "$((h - 12)) PM"; fi
}
jesc() { printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'; }
PLUGINS="benflixShouldShrink benflixPrepare benflixCheckNewFile benflixKeepBackup benflixReport"
API=http://127.0.0.1:8265/api/v2
say() { echo; echo "== $*"; }
problem() { echo "  PROBLEM  $*"; }

HOST_IP=$(ip -4 -o addr show br0 2>/dev/null | awk '{print $4}' | cut -d/ -f1 | head -1)
[ -n "$HOST_IP" ] || HOST_IP=$(hostname -I 2>/dev/null | awk '{print $1}')
[ -n "$HOST_IP" ] || HOST_IP=127.0.0.1

say "Getting the Glowfin Tdarr files from GitHub"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
for f in benflix-shrink-flow.json tdarr-watch.sh; do
  wget -qO "$TMP/$f" "$RAW/$f" || { problem "Couldn't download $f. Check Tower's internet and try again."; exit 1; }
done
for p in $PLUGINS; do
  wget -qO "$TMP/$p.js" "$RAW/plugins/benflix/$p/1.0.0/index.js" || { problem "Couldn't download $p"; exit 1; }
done
echo "  ok  downloaded"

say "Finding the folders to shrink"
FOLDERS=()
OFF_FOUND=()
while IFS= read -r d; do
  name=$(basename "$d")
  echo "$name" | grep -qiE "$FOLDER_SKIP" && continue
  # Only folders that actually hold videos
  [ -n "$(find "$d" -maxdepth 5 -type f \( -iname '*.mkv' -o -iname '*.mp4' -o -iname '*.m4v' \) -print -quit 2>/dev/null)" ] || continue
  # Switched off in Harbor
  if [ -n "$FOLDERS_OFF" ] && printf '%s\n' "$FOLDERS_OFF" | tr '|' '\n' | grep -qxF "$name"; then
    OFF_FOUND+=("$name"); continue
  fi
  FOLDERS+=("$name")
done < <(find "$MEDIA" -mindepth 1 -maxdepth 1 -type d -iname "*$FOLDER_MATCH*" | sort)
if [ ${#FOLDERS[@]} -eq 0 ]; then problem "No video folders found inside $MEDIA"; exit 1; fi
for d in "${FOLDERS[@]}"; do echo "  ok  $MEDIA/$d"; done
for d in "${OFF_FOUND[@]}"; do echo "  --  $MEDIA/$d (switched off in Angler)"; done

say "Finding the Arc graphics card"
GPU=""
for n in /dev/dri/by-path/pci-*-render; do
  [ -e "$n" ] || continue
  pci=$(basename "$n" | sed 's/^pci-\(.*\)-render$/\1/')
  vendor=$(cat "/sys/bus/pci/devices/$pci/vendor" 2>/dev/null)
  # The Intel card that isn't the built-in one (00:02.0) is the Arc
  if [ "$vendor" = "0x8086" ] && [ "$pci" != "0000:00:02.0" ]; then GPU=$(readlink -f "$n"); fi
done
if [ -z "$GPU" ] && [ -e /dev/dri/renderD129 ]; then GPU=/dev/dri/renderD129; fi
if [ -z "$GPU" ] && [ "$ENCODER" = "qsv" ]; then problem "Couldn't find the Arc card in /dev/dri"; exit 1; fi
[ -n "$GPU" ] && echo "  ok  $GPU"

say "Finding Sonarr and Radarr (to know each title's original language)"
find_arr() { # $1 = sonarr or radarr, $2 = usual port. Sets ${1}_url, ${1}_key, arr_root
  local c cfg key port base
  c=$(docker ps --format '{{.Names}}' | grep -i "$1" | head -1)
  if [ -z "$c" ]; then echo "  note  No running $1 app, anime falls back to Japanese"; return 0; fi
  cfg=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")/config.xml
  # The settings file on Tower, or read from inside the app when its folder can't be found (binhex-radarr)
  local xml
  xml=$(cat "$cfg" 2>/dev/null || docker exec "$c" cat /config/config.xml 2>/dev/null)
  key=$(printf '%s\n' "$xml" | sed -n 's:.*<ApiKey>\(.*\)</ApiKey>.*:\1:p' | head -1)
  port=$(printf '%s\n' "$xml" | sed -n 's:.*<Port>\(.*\)</Port>.*:\1:p' | head -1)
  base=$(printf '%s\n' "$xml" | sed -n 's:.*<UrlBase>\(.*\)</UrlBase>.*:\1:p' | head -1)
  [ -n "$port" ] || port=$2
  if [ -z "$key" ] || ! curl -fs -m 5 -H "X-Api-Key: $key" "http://$HOST_IP:$port$base/api/v3/system/status" >/dev/null; then
    echo "  note  Found $c but couldn't use it, anime falls back to Japanese"; return 0
  fi
  printf -v "${1}_url" '%s' "http://$HOST_IP:$port$base"
  printf -v "${1}_key" '%s' "$key"
  local root
  root=$(docker inspect -f '{{range .Mounts}}{{if eq .Source "'"$MEDIA"'"}}{{.Destination}}{{end}}{{end}}' "$c")
  [ -n "$root" ] && arr_root=$root
  echo "  ok  $c (http://$HOST_IP:$port$base, Media is $root there)"
}
sonarr_url="" sonarr_key="" radarr_url="" radarr_key="" arr_root=/data
find_arr sonarr 8989
find_arr radarr 7878

say "Starting Tdarr"
mkdir -p "$APP/server" "$APP/configs" "$APP/logs" "$CACHE" "$BACKUP"
chown 99:100 "$BACKUP" "$CACHE" 2>/dev/null
[ -f "$BACKUP/shrink-log.txt" ] && chown 99:100 "$BACKUP/shrink-log.txt" && chmod 664 "$BACKUP/shrink-log.txt"
RECIPE="v$SETUP_VERSION gpu=$GPU media=$MEDIA backup=$BACKUP cache=$CACHE"
running=$(docker inspect -f '{{.State.Running}}' tdarr 2>/dev/null)
if [ "$running" = "true" ] && [ "$(cat "$APP/benflix-recipe.txt" 2>/dev/null)" = "$RECIPE" ]; then
  echo "  ok  already running"
else
  docker rm -f tdarr >/dev/null 2>&1
  dev=()
  # The whole /dev/dri, so each card keeps its real name (renaming the Arc to renderD128 broke Quick Sync,
  # 2026-11-16). The flow picks the Arc by its name, so the built-in graphics stays free for everything else.
  [ -n "$GPU" ] && dev=(--device /dev/dri)
  if ! docker run -d --name tdarr --restart unless-stopped --memory=8g \
    -p 8265:8265 -p 8266:8266 "${dev[@]}" \
    -e serverIP=0.0.0.0 -e serverPort=8266 -e webUIPort=8265 -e internalNode=true -e inContainer=true \
    -e ffmpegVersion=8 -e nodeName=TowerNode -e auth=false -e PUID=99 -e PGID=100 -e UMASK_SET=002 \
    -e TZ=America/New_York \
    -v "$APP/server":/app/server -v "$APP/configs":/app/configs -v "$APP/logs":/app/logs \
    -v "$MEDIA":/media -v "$CACHE":/temp -v "$BACKUP":/backup \
    -l net.unraid.docker.webui="http://[IP]:[PORT:8265]/" \
    -l net.unraid.docker.icon="https://raw.githubusercontent.com/selfhosters/unRAID-CA-templates/master/templates/img/tdarr.png" \
    "$IMAGE" >/dev/null; then
    problem "Tdarr didn't start"; exit 1
  fi
  echo "$RECIPE" >"$APP/benflix-recipe.txt"
  echo "  ok  started (first start downloads a few things, up to a few minutes)"
fi

# Wait for Tdarr and its built-in worker to be ready
NODE=""
for i in $(seq 1 90); do
  if curl -fs -m 5 "$API/status" 2>/dev/null | grep -q '"good"'; then
    NODE=$(curl -fs -m 5 "$API/get-nodes" 2>/dev/null | sed -n 's/^{"\([^"]*\)".*/\1/p')
    [ -n "$NODE" ] && break
  fi
  sleep 4
done
if [ -z "$NODE" ]; then problem "Tdarr didn't answer after 6 minutes. Run this again, or paste: docker logs tdarr --tail 40"; exit 1; fi
echo "  ok  Tdarr is answering"

db() { # $1 = collection, $2 = mode, $3 = id, $4 = json object (or empty)
  local obj=${4:-"{}"}
  curl -fs -m 30 -X POST "$API/cruddb" -H 'content-type: application/json' \
    -d "{\"data\":{\"collection\":\"$1\",\"mode\":\"$2\",\"docID\":\"$3\",\"obj\":$obj}}"
}
post() { curl -fs -m 30 -X POST "$API/$1" -H 'content-type: application/json' -d "$2"; }

say "Adding the Glowfin shrink steps"
LOCAL="$APP/server/Tdarr/Plugins/FlowPlugins/LocalFlowPlugins/benflix"
for p in $PLUGINS; do
  mkdir -p "$LOCAL/$p/1.0.0"
  cp "$TMP/$p.js" "$LOCAL/$p/1.0.0/index.js"
done
chown -R 99:100 "$LOCAL"
post sync-plugins '{"data":{}}' >/dev/null
echo "  ok  5 Glowfin steps"

esc() { printf '%s' "$1" | sed -e 's/[\/&|]/\\&/g'; }
sed -e "s|__EPISODE_MIN_MB__|$EPISODE_MIN_MB|" -e "s|__EPISODE_MAX_MB__|$EPISODE_MAX_MB|" -e "s|__MOVIE_MIN_MB__|$MOVIE_MIN_MB|" \
  -e "s|__MOVIE_MAX_MB__|$MOVIE_MAX_MB|" -e "s|__AIM__|$AIM|" -e "s|__FLOOR_MB_MIN__|$FLOOR_MB_MIN|" -e "s|__HEVC_MAX_CUT__|$HEVC_MAX_CUT|" \
  -e "s|__PICTURE_CHECK__|$PICTURE_CHECK|" -e "s|__MIN_FREE_GB__|$MIN_FREE_GB|" -e "s|__TRIM__|$TRIM_LANGUAGES|" \
  -e "s|__ENCODER__|$ENCODER|" -e "s|__DEVICE__|${GPU:-/dev/dri/renderD128}|" -e "s|__BACKUP__|/backup|" -e "s|__ARR_ROOT__|$(esc "$arr_root")|" \
  -e "s|__RADARR_URL__|$(esc "$radarr_url")|" -e "s|__RADARR_KEY__|$(esc "$radarr_key")|" \
  -e "s|__SONARR_URL__|$(esc "$sonarr_url")|" -e "s|__SONARR_KEY__|$(esc "$sonarr_key")|" \
  "$TMP/benflix-shrink-flow.json" | tr -d '\n' >"$TMP/flow.json"
db FlowsJSONDB removeOne benflix_shrink >/dev/null
if db FlowsJSONDB insert benflix_shrink "$(cat "$TMP/flow.json")" >/dev/null \
  && db FlowsJSONDB getById benflix_shrink | grep -q benflixPrepare; then
  echo "  ok  flow \"Glowfin shrink\""
else
  problem "Couldn't save the flow"; exit 1
fi

say "Adding the libraries (works $(hour_word "$NIGHT_START") to $(hour_word "$NIGHT_END"))"
schedule=""
for day in Sun Mon Tue Wed Thur Fri Sat; do
  for h in $(seq 0 23); do
    a=$(printf '%02d' "$h"); b=$(printf '%02d' $(((h + 1) % 24)))
    on=false
    if night_hour "$h"; then on=true; fi
    schedule="$schedule{\"_id\":\"$day:$a-$b\",\"checked\":$on},"
  done
done
schedule="[${schedule%,}]"
n=0
KEEP_IDS=" "
for d in "${FOLDERS[@]}"; do
  id="benflix_$(echo "$d" | tr 'A-Z' 'a-z' | tr -c 'a-z0-9' '_' | sed 's/_*$//')"
  name=$(printf '%s' "$d" | sed 's/["\\]//g')
  KEEP_IDS="$KEEP_IDS$id "
  lib="{\"name\":\"$name\",\"folder\":\"/media/$name\",\"cache\":\"/temp\",\"output\":\"\",
\"priority\":$n,\"foldersToIgnore\":\"\",\"foldersToIgnoreCaseInsensitive\":false,
\"folderWatchScanInterval\":30,\"scannerThreadCount\":2,\"folderToFolderConversion\":false,
\"folderToFolderConversionDeleteSource\":false,\"folderToFolderRecordHistory\":true,\"copyIfConditionsMet\":false,
\"container\":\".mkv\",\"containerFilter\":\"mkv,mp4,m4v\",\"folderWatching\":true,\"useFsEvents\":false,
\"scheduledScanFindNew\":true,\"processLibrary\":true,\"processTranscodes\":true,\"processHealthChecks\":false,
\"scanOnStart\":true,\"exifToolScan\":true,\"mediaInfoScan\":true,\"ffprobeShowData\":false,\"isDirectoryLibrary\":false,
\"closedCaptionScan\":false,\"scanButtons\":true,\"scanFound\":\"\",\"navItemSelected\":\"navSourceFolder\",
\"pluginIDs\":[],\"pluginCommunity\":true,\"handbrake\":false,\"ffmpeg\":true,\"handbrakescan\":true,\"ffmpegscan\":true,
\"preset\":\"\",\"flowId\":\"benflix_shrink\",
\"decisionMaker\":{\"settingsPlugin\":false,\"settingsFlows\":true,\"settingsVideo\":false,\"videoExcludeSwitch\":true,
\"video_codec_names_exclude\":[],\"video_size_range_include\":{\"min\":0,\"max\":100000},
\"video_height_range_include\":{\"min\":0,\"max\":3000},\"video_width_range_include\":{\"min\":0,\"max\":4000},
\"settingsAudio\":false,\"audioExcludeSwitch\":true,\"audio_codec_names_exclude\":[],
\"audio_size_range_include\":{\"min\":0,\"max\":10}},
\"schedule\":$schedule,
\"holdNewFiles\":false,\"holdFor\":3600,\"holdForDisplayUnit\":\"hours\",\"pluginStackOverview\":true,
\"filterResolutionsSkip\":\"\",\"filterCodecsSkip\":\"\",\"filterContainersSkip\":\"\",\"filterHardlinked\":false,
\"processPluginsSequentially\":true}"
  lib=$(printf '%s' "$lib" | tr -d '\n')
  if db LibrarySettingsJSONDB getById "$id" | grep -q '"_id"'; then
    db LibrarySettingsJSONDB update "$id" "$lib" >/dev/null
  else
    db LibrarySettingsJSONDB insert "$id" "$(printf '%s' "$lib" | sed 's/^{/{"_id":"'"$id"'","createdAt":'"$(date +%s)000"',"totalHealthCheckCount":0,"totalTranscodeCount":0,"sizeDiff":0,/')" >/dev/null
  fi
  if db LibrarySettingsJSONDB getById "$id" | grep -q benflix_shrink; then
    echo "  ok  $name"
  else
    problem "Couldn't save the $name library"; exit 1
  fi
  post scan-files "{\"data\":{\"scanConfig\":{\"dbID\":\"$id\",\"arrayOrPath\":\"/media/$name\",\"mode\":\"scanFindNew\"}}}" >/dev/null
  n=$((n + 1))
done

say "Removing libraries it shouldn't have (your files are never touched)"
# Tdarr can make its own library over all of Media with its default rules (it did on Tower, 2026-11-16).
# Those rules would re-encode everything on the CPU, so only the Benflix libraries may stay, and only for
# folders that are switched on (a folder switched off in Harbor loses its library; its files stay as they are).
others=$(docker exec tdarr node -e '
const h=require("http");
const q=h.request({host:"127.0.0.1",port:8265,path:"/api/v2/cruddb",method:"POST",headers:{"content-type":"application/json"}},s=>{
  let d="";s.on("data",c=>d+=c);s.on("end",()=>{for(const l of JSON.parse(d||"[]")){
    if(!process.argv[1].includes(" "+l._id+" "))console.log(l._id+"\t"+(l.name||"")+"\t"+(l.folder||""));}});});
q.end(JSON.stringify({data:{collection:"LibrarySettingsJSONDB",mode:"getAll"}}));' "$KEEP_IDS" 2>/dev/null)
if [ -z "$others" ]; then
  echo "  ok  none"
else
  while IFS=$'\t' read -r lid lname lfolder; do
    [ -n "$lid" ] || continue
    post remove-library-files "{\"data\":{\"DB\":\"$lid\"}}" >/dev/null
    db LibrarySettingsJSONDB removeOne "$lid" >/dev/null
    echo "  ok  removed \"$lname\" ($lfolder)"
  done <<<"$others"
fi

say "One GPU worker, nothing on the CPU"
limits=$(curl -fs -m 10 "$API/get-nodes" | grep -o '"workerLimits":{[^}]*}' | head -1)
set_limit() { # $1 = worker type, $2 = how many
  local now i
  now=$(printf '%s' "$limits" | sed -n "s/.*\"$1\":\([0-9]*\).*/\1/p" | head -1)
  now=${now:-0}
  for ((i = now; i < $2; i++)); do post alter-worker-limit "{\"data\":{\"nodeID\":\"$NODE\",\"process\":\"increase\",\"workerType\":\"$1\"}}" >/dev/null; done
  for ((i = now; i > $2; i--)); do post alter-worker-limit "{\"data\":{\"nodeID\":\"$NODE\",\"process\":\"decrease\",\"workerType\":\"$1\"}}" >/dev/null; done
}
gpu_workers=1
[ "$ENCODER" = "cpu" ] && gpu_workers=0
set_limit transcodegpu $gpu_workers
set_limit transcodecpu $((1 - gpu_workers))
set_limit healthcheckgpu 0
set_limit healthcheckcpu 0
# Tdarr counts our flow as a "CPU" job, so the GPU worker must be allowed to take CPU jobs (2026-11-17:
# without this nothing ran all night)
post update-node "{\"data\":{\"nodeID\":\"$NODE\",\"nodeUpdates\":{\"allowGpuDoCpu\":true}}}" >/dev/null
echo "  ok  $(curl -fs -m 10 "$API/get-nodes" | grep -o '"workerLimits":{[^}]*}' | head -1)"

if [ -z "${TDARR_TEST:-}" ]; then
  say "Watcher: pauses while someone watches, clears old backups, keeps this up to date"
  mkdir -p /boot/config/benflix
  # Swapped in one go: the watcher may be the one running this, and it must not change under its own feet
  cp "$TMP/tdarr-watch.sh" /boot/config/benflix/tdarr-watch.sh.new && mv /boot/config/benflix/tdarr-watch.sh.new /boot/config/benflix/tdarr-watch.sh
  printf 'BACKUP=%s\nBACKUP_DAYS=%s\nRAW=%s\nAPP=%s\nMEDIA=%s\nNIGHT_START=%s\nNIGHT_END=%s\n' \
    "$BACKUP" "$BACKUP_DAYS" "$RAW" "$APP" "$MEDIA" "$NIGHT_START" "$NIGHT_END" >/boot/config/benflix/tdarr-watch.env
  cron=/boot/config/plugins/dynamix/benflix-tdarr.cron
  {
    echo "# Benflix Tdarr: pause while someone watches (every 2 minutes), tidy + self-update (hourly)"
    echo "*/2 * * * * /bin/bash /boot/config/benflix/tdarr-watch.sh pause >/dev/null 2>&1"
    echo "*/2 * * * * /bin/bash /boot/config/benflix/tdarr-watch.sh harbor >/dev/null 2>&1"
    echo "41 * * * * /bin/bash /boot/config/benflix/tdarr-watch.sh hourly >/dev/null 2>&1"
  } >"$cron"
  if command -v update_cron >/dev/null 2>&1; then update_cron; else
    (crontab -l 2>/dev/null | grep -v benflix/tdarr-watch.sh; grep -v '^#' "$cron") | crontab -
  fi
  echo "  ok  every 2 minutes + hourly"
  # Remember exactly what was installed, so the hourly check knows when GitHub has something new
  mkdir -p "$APP/benflix-installed"
  cp "$TMP"/* "$APP/benflix-installed/" 2>/dev/null
  wget -qO "$APP/benflix-installed/setup-tdarr.sh" "$RAW/setup-tdarr.sh"
  # Which Harbor settings are in use now (the watcher re-runs this when Harbor saves new ones)
  if [ -f "$SETTINGS_FILE" ]; then cp "$SETTINGS_FILE" "$APP/benflix-installed/settings.env"; else rm -f "$APP/benflix-installed/settings.env"; fi
  # New rules or new size goals: files that were left alone before get looked at again tonight
  rules_key="$RULES_VERSION $EPISODE_MAX_MB $MOVIE_MAX_MB $HEVC_MAX_CUT"
  if [ "$(cat "$APP/benflix-installed/rules-key" 2>/dev/null)" != "$rules_key" ]; then
    echo "  ok  files skipped before will be looked at again tonight (new size goals)"
    /bin/bash /boot/config/benflix/tdarr-watch.sh recheck </dev/null >/dev/null 2>&1 &
    echo "$rules_key" >"$APP/benflix-installed/rules-key"
  fi
fi

say "Picture check (compares a few short clips after shrinking)"
PICTURE_WORKS=false
if docker exec tdarr sh -c 'for f in tdarr-ffmpeg ffmpeg /usr/lib/jellyfin-ffmpeg/ffmpeg; do command -v "$f" >/dev/null 2>&1 && "$f" -hide_banner -filters 2>/dev/null; done' 2>/dev/null | grep -q libvmaf; then
  PICTURE_WORKS=true
  if [ "$PICTURE_CHECK" = true ]; then echo "  ok  on"; else echo "  ok  works, but switched off"; fi
else
  echo "  note  Tdarr's video tools can't do the picture check, so only the size checks run"
fi

# Download sizes (Ben 2026-11-22: "good-quality downloads, let the shrinker do the rest"). The "preferred size"
# of the 720p/1080p qualities changes; minimum and Remux sizes stay as they are.
# Maximum (Ben 2026-12-08, A Vigilante stuck on Missing): a maximum lower than these is raised to them, so
# normal good copies are not turned away (Radarr's cap was 3.6 GB for a 92 minute movie, every 4-5 GB copy
# was rejected). In MB a minute: 1080p 100 (about 9 GB for a 90 minute movie), 720p 70. "No limit" stays.
say "Download sizes in Sonarr and Radarr"
DL_DONE=""
case "$DOWNLOAD_SIZES" in good) pref1080=60 pref720=40 ;; small) pref1080=16 pref720=12 ;; *) pref1080="" ;; esac
max1080=100 max720=70
if [ -z "$pref1080" ]; then
  echo "  ok  left as they are"
else
  for kind in sonarr radarr; do
    url_var="${kind}_url" key_var="${kind}_key"
    [ -n "${!url_var}" ] && [ -n "${!key_var}" ] || { echo "  note  $kind not found, skipped"; continue; }
    n=$(docker exec -i tdarr node -e '
const [base,key,p1080,p720,m1080,m720]=process.argv.slice(1);
const go=(method,path,body)=>new Promise((ok,no)=>{const u=new URL(base.replace(/\/+$/,"")+path);
  const lib=require(u.protocol==="https:"?"https":"http");
  const q=lib.request(u,{method,headers:{"X-Api-Key":key,"content-type":"application/json"},timeout:20000},s=>{let d="";
    s.on("data",c=>d+=c);s.on("end",()=>s.statusCode<300?ok(d?JSON.parse(d):null):no(new Error("HTTP "+s.statusCode)))});
  q.on("timeout",()=>q.destroy(new Error("timed out")));q.on("error",no);q.end(body?JSON.stringify(body):undefined);});
(async()=>{const defs=await go("GET","/api/v3/qualitydefinition");const changed=[];
  for(const d of defs){const q=d.quality||{};if(/remux/i.test(q.name||"")||![720,1080].includes(q.resolution))continue;
    let edit=false;const most=Number(q.resolution===1080?m1080:m720);if(d.maxSize&&d.maxSize<most){d.maxSize=most;edit=true;}
    let want=Number(q.resolution===1080?p1080:p720);if(d.maxSize&&want>d.maxSize)want=d.maxSize;if(d.minSize&&want<d.minSize)want=d.minSize;
    if(d.preferredSize!==want){d.preferredSize=want;edit=true;}if(edit)changed.push(d);}
  if(changed.length)await go("PUT","/api/v3/qualitydefinition/update",changed);console.log(changed.length);
})().catch(e=>{console.error(e.message);process.exit(1)});' "${!url_var}" "${!key_var}" "$pref1080" "$pref720" "$max1080" "$max720" 2>&1)
    if [[ "$n" =~ ^[0-9]+$ ]]; then
      echo "  ok  $kind ($n sizes changed)"; DL_DONE="$DL_DONE $kind"
    else
      echo "  note  couldn't change $kind's sizes: $n"
    fi
  done
fi
DL_DONE=${DL_DONE# }

# What Harbor's Shrinker page shows: the settings in use and the folders
json_list() { local out="" x; for x in "$@"; do out="$out\"$(jesc "$x")\","; done; printf '[%s]' "${out%,}"; }
{
  printf '{"version":%s,"at":"%s","gpu":"%s","encoder":"%s",' "$SETUP_VERSION" "$(date -Iseconds)" "$(jesc "${GPU:-}")" "$ENCODER"
  printf '"folders":%s,"folders_off":%s,' "$(json_list "${FOLDERS[@]}")" "$(json_list "${OFF_FOUND[@]}")"
  printf '"picture_check_works":%s,"download_sizes_set":"%s",' "$PICTURE_WORKS" "$(jesc "$DL_DONE")"
  printf '"settings":{"night_start":%s,"night_end":%s,"episode_min_mb":%s,"episode_max_mb":%s,"movie_min_mb":%s,"movie_max_mb":%s,' \
    "$NIGHT_START" "$NIGHT_END" "$EPISODE_MIN_MB" "$EPISODE_MAX_MB" "$MOVIE_MIN_MB" "$MOVIE_MAX_MB"
  printf '"aim":"%s","floor_mb_min":%s,"hevc_max_cut":%s,"picture_check":%s,"download_sizes":"%s",' "$AIM" "$FLOOR_MB_MIN" "$HEVC_MAX_CUT" "$PICTURE_CHECK" "$DOWNLOAD_SIZES"
  printf '"backup_days":%s,"min_free_gb":%s,"trim_languages":%s}}\n' "$BACKUP_DAYS" "$MIN_FREE_GB" "$TRIM_LANGUAGES"
} >"$APP/benflix-setup.json.tmp" && mv "$APP/benflix-setup.json.tmp" "$APP/benflix-setup.json"
chmod 644 "$APP/benflix-setup.json" 2>/dev/null

echo
echo "All done. Tdarr's page: http://$HOST_IP:8265"
echo "It shrinks between $(hour_word "$NIGHT_START") and $(hour_word "$NIGHT_END"). What it did: $BACKUP/shrink-log.txt"
echo "Paste everything above to Claude if any line says PROBLEM."
