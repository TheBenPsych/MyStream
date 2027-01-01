#!/bin/bash
# Benflix helper: lets Benflix play your RomM games right on the TV or phone, and powers the
# Tower tools on Benflix's Server page (apps, downloads, how busy Tower is, track tidy).
# The helper sends each game's files, your BIOS files and your saves to Benflix, and keeps the saves
# (one folder per Jellyfin account) in Games/saves. It also works out where the intro and credits
# really are in every episode, for Benflix's Skip buttons (saved in appdata/benflix-skips).
# Safe to run again any time.
#
# Run on the Unraid server (Tools > Terminal):
#   curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-games-helper-setup.sh | bash

GAMES=/mnt/user/Homelab/Games
ROMS=$GAMES/roms
BIOS=$GAMES/bios
SAVES=$GAMES/saves
APP=/mnt/user/appdata/benflix-games
MEDIA=/mnt/user/Homelab/Media
TRACKS=/mnt/user/appdata/benflix-tracks
LIVETV=/mnt/user/appdata/benflix-livetv
SKIPS=/mnt/user/appdata/benflix-skips
MUSICDATA=/mnt/user/appdata/benflix-music
BOOKSDATA=/mnt/user/appdata/benflix-books
OLD=/mnt/user/appdata/wolf/benflix
RAW=https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server

say() { printf '\n== %s ==\n' "$1"; }

# Unraid's drives first (2027-01-01): a folder made under /mnt/user before Unraid has mounted it lands in memory,
# Unraid then can't put the real one there, and Docker starts empty. The hourly check runs this too.
if ! mountpoint -q /mnt/user 2>/dev/null; then
  echo "  PROBLEM  Tower's drives aren't started yet. Start them in Unraid > Main, then run this again."
  exit 1
fi

HEALTH=/mnt/user/appdata/benflix-health
mkdir -p "$APP" "$BIOS" "$SAVES" "$TRACKS" "$LIVETV" "$SKIPS" "$MUSICDATA" "$BOOKSDATA" "$HEALTH"
# Books: the folders the Books door reads (Chaptarr fills Books and Audiobooks; manga goes in Manga by hand)
for d in Books Audiobooks Manga; do
  [ -d "$MEDIA/$d" ] || { mkdir -p "$MEDIA/$d"; chown nobody:users "$MEDIA/$d" 2>/dev/null; }
done
# Music: the Music folder Jellyfin reads, the drop folder that sorts itself, and a spot for leftovers
mkdir -p "$MEDIA/Music" "$MEDIA/Music Drop" "$MEDIA/Music Leftovers"
chown nobody:users "$MEDIA/Music" "$MEDIA/Music Drop" "$MEDIA/Music Leftovers" 2>/dev/null
chmod 777 "$MEDIA/Music Drop"
mkdir -p "$MEDIA/One Pace Drop"; chown nobody:users "$MEDIA/One Pace Drop" 2>/dev/null; chmod 777 "$MEDIA/One Pace Drop"
chmod 777 "$SAVES"
HOST_IP=$(ip -4 route get 1.1.1.1 2>/dev/null | sed -n 's/.* src \([0-9.]*\).*/\1/p')
[ -n "$HOST_IP" ] || HOST_IP=$(hostname -i 2>/dev/null | awk '{print $1}')
[ -n "$HOST_IP" ] || HOST_IP=10.0.0.58
echo "Tower's home address right now: $HOST_IP"

say "Downloading the helper"
# Safety net: the new helper is downloaded beside the working one and checked first. A helper with a
# mistake in it is never switched to, and the working one is kept as a copy to go back to.
NEW=$APP/.new
GOOD=$APP/.last-good
rm -rf "$NEW"; mkdir -p "$NEW"
for f in benflix-games-helper.py benflix_server_tools.py benflix_livetv.py benflix_livetv_lineup.py benflix_web.py benflix_skips.py benflix_music.py benflix_wrong.py benflix_foryou.py benflix_coming.py benflix_care.py benflix_arrivals.py benflix_specials.py benflix_watchorder.py benflix_subdub.py benflix_spelling.py benflix_seafriends.py benflix_onepace.py benflix_onepace_get.py benflix_extras.py benflix_famous.py benflix_scenes.py benflix_posters.py benflix_keeper.py benflix_books.py benflix_booklists.py benflix_openbook.py benflix_harbor_media.py benflix_lobby.py benflix_health.py benflix_nightwatch.py benflix_tvready.py benflix_unstick.py benflix_dockerspace.py benflix_gamestream.py benflix_reports.py benflix_quiet.py benflix_sources.py benflix_mal.py benflix_devicecheck.py benflix-fix-tracks.py benflix-web.html benflix-health.sh; do
  if curl -fsSL -4 --connect-timeout 15 -m 120 --retry 3 "$RAW/$f" -o "$NEW/$f"; then echo "  ok  $f"; else
    echo "  PROBLEM  Couldn't download $f. Check the server has internet."
    rm -rf "$NEW"
    exit 1
  fi
done
CHECK_IMAGE=benflix-helper:2
docker image inspect "$CHECK_IMAGE" >/dev/null 2>&1 || CHECK_IMAGE=python:3.12-alpine
HELPER_KEPT=""
if docker image inspect "$CHECK_IMAGE" >/dev/null 2>&1 && ! docker run --rm -v "$NEW:/n:ro" "$CHECK_IMAGE" \
  python -c 'import ast,glob,sys
for f in sorted(glob.glob("/n/*.py")):
    try: ast.parse(open(f, encoding="utf-8").read(), f)
    except SyntaxError as e: sys.exit("%s line %s: %s" % (f, e.lineno, e.msg))'; then
  if [ -f "$APP/benflix-games-helper.py" ]; then
    echo "  PROBLEM  The new helper has a mistake in it, so Tower is keeping the one that works. Send this output to Claude."
    HELPER_KEPT=1
    # Remembered, so the hourly check doesn't try this same broken one again
    rm -rf "$APP/.rejected"; mkdir -p "$APP/.rejected"; cp "$NEW"/*.py "$APP/.rejected"/
  else
    echo "  PROBLEM  The new helper has a mistake in it. Send this output to Claude."
    rm -rf "$NEW"
    exit 1
  fi
fi
if [ -z "$HELPER_KEPT" ]; then
  if [ -f "$APP/benflix-games-helper.py" ] && curl -fs -m 5 http://127.0.0.1:8097/health 2>/dev/null | grep -q '"ok": true'; then
    # The helper running right now answers, so its files are a good copy to go back to
    rm -rf "$GOOD"; mkdir -p "$GOOD"; cp "$APP"/*.py "$GOOD"/ 2>/dev/null
  fi
  cp "$NEW"/*.py "$APP"/
fi
# Tower health runs on Tower itself (see benflix-health.sh); kept beside the helper so the hourly check can compare it
cp "$NEW/benflix-health.sh" "$APP/benflix-health.sh" 2>/dev/null
rm -rf "$NEW"

say "Downloading Glowfin for web browsers"
mkdir -p "$APP/web"
if curl -fsSL -4 --connect-timeout 15 -m 60 --retry 3 "$RAW/web/files.txt" -o "$APP/web/files.txt"; then
  bad=0
  while IFS= read -r f; do
    [ -n "$f" ] || continue
    mkdir -p "$APP/web/$(dirname "$f")"
    curl -fsSL -4 --connect-timeout 15 -m 300 --retry 3 "$RAW/web/$f" -o "$APP/web/$f" || bad=1
  done < "$APP/web/files.txt"
  if [ "$bad" = 0 ]; then echo "  ok  $(grep -c . "$APP/web/files.txt") files"; else echo "  PROBLEM  Some web files didn't download. Run this command again."; fi
else
  echo "  PROBLEM  Couldn't download the web version. Check the server has internet."
fi

say "RomM login for the helper"
ENV=$APP/helper.env
if [ ! -f "$ENV" ] && [ -f "$OLD/helper.env" ]; then
  cp "$OLD/helper.env" "$ENV"
  echo "  Copied the login from the old game streaming setup"
fi
if [ -f "$ENV" ]; then
  echo "  Using the saved login (delete $ENV to change it)"
else
  printf "  Your RomM username: "
  read -r RU </dev/tty
  printf "  Your RomM password (it won't show while typing): "
  read -rs RP </dev/tty
  echo
  printf 'ROMM_USER=%s\nROMM_PASS=%s\n' "$RU" "$RP" >"$ENV"
fi
chmod 600 "$ENV"
# shellcheck disable=SC1090
. "$ENV"
code=$(curl -s -o /dev/null -w '%{http_code}' -u "$ROMM_USER:$ROMM_PASS" "http://127.0.0.1:8095/api/roms?limit=1")
case $code in
  200) echo "  ok  RomM accepted the login" ;;
  401 | 403) echo "  PROBLEM  RomM didn't accept that login ($code). Run: rm $ENV  then run this command again." ;;
  *) echo "  PROBLEM  RomM answered $code. Is RomM running on port 8095?" ;;
esac

say "Finding Jellyfin"
JF=""
for u in http://127.0.0.1:8096 "http://$HOST_IP:8096"; do
  curl -fs -m 5 "$u/System/Info/Public" >/dev/null && JF=$u && break
done
if [ -z "$JF" ]; then
  for c in $(docker ps --format '{{.Names}}' | grep -i jellyfin); do
    ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
    [ -n "$ipaddr" ] && curl -fs -m 5 "http://$ipaddr:8096/System/Info/Public" >/dev/null && JF="http://$ipaddr:8096" && break
  done
fi
if [ -n "$JF" ]; then echo "  ok  $JF"; else
  JF=http://127.0.0.1:8096
  echo "  PROBLEM  Couldn't find Jellyfin on port 8096. Send this output to Claude."
fi

say "Connecting Sonarr and Radarr (for the Server page)"
# Reads each app's key from its own settings file, then finds an address the helper can reach
TOOLS_ENV=$APP/tools.env
: >"$TOOLS_ENV"
chmod 600 "$TOOLS_ENV"
# Yes when Angler has taken over this app's job (the switch-over page), so the old app is stopped on purpose.
# Asks Angler itself, so an app that is only broken or turned off still shows as a problem.
angler_does() { # $1 = sonarr or radarr
  local dir port
  dir=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' harbor 2>/dev/null)
  port=$(docker inspect -f '{{range $p, $b := .HostConfig.PortBindings}}{{if eq $p "6262/tcp"}}{{range $b}}{{.HostPort}}{{end}}{{end}}{{end}}' harbor 2>/dev/null)
  [ -n "$dir" ] && [ -f "$dir/glowfin-key" ] || return 1
  curl -fs -m 15 -H "X-Api-Key: $(tr -d '[:space:]' <"$dir/glowfin-key")" "http://127.0.0.1:${port:-6262}/api/v1/harbor/link" \
    | grep -Eq "\"$1\": *\{\"by\": *\"harbor\""
}
find_arr() { # $1 = sonarr or radarr, $2 = usual port
  local c cfg key port base ipaddr u
  c=$(docker ps -a --format '{{.Names}}' | grep -i "$1" | head -1)
  if [ -z "$c" ]; then echo "  skip  No $1 app found"; return; fi
  cfg=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")/config.xml
  if [ ! -f "$cfg" ]; then echo "  PROBLEM  Couldn't find $1's settings file ($cfg)"; return; fi
  key=$(sed -n 's:.*<ApiKey>\(.*\)</ApiKey>.*:\1:p' "$cfg" | head -1)
  port=$(sed -n 's:.*<Port>\(.*\)</Port>.*:\1:p' "$cfg" | head -1)
  base=$(sed -n 's:.*<UrlBase>\(.*\)</UrlBase>.*:\1:p' "$cfg" | head -1)
  [ -n "$port" ] || port=$2
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port$base" "http://$HOST_IP:$port$base" ${ipaddr:+"http://$ipaddr:$port$base"}; do
    if curl -fs -m 5 -H "X-Api-Key: $key" "$u/api/v3/system/status" >/dev/null; then
      NAME=$(echo "$1" | tr '[:lower:]' '[:upper:]')
      printf '%s_URL=%s\n%s_KEY=%s\n' "$NAME" "$u" "$NAME" "$key" >>"$TOOLS_ENV"
      echo "  ok  $c ($u)"
      return
    fi
  done
  if angler_does "$1"; then
    # Its address is still saved, so "Put it back" in Angler works without running this again
    NAME=$(echo "$1" | tr '[:lower:]' '[:upper:]')
    printf '%s_URL=%s\n%s_KEY=%s\n' "$NAME" "http://127.0.0.1:$port$base" "$NAME" "$key" >>"$TOOLS_ENV"
    echo "  ok  Angler does this job now, so $c is stopped on purpose"
    return
  fi
  echo "  PROBLEM  Found $c but couldn't reach it on port $port. Send this output to Claude."
}
find_arr sonarr 8989
find_arr radarr 7878

say "Connecting Prowlarr (for finding show specials inside complete-series packs)"
find_prowlarr() {
  local c cfg key port base ipaddr u
  c=$(docker ps -a --format '{{.Names}}' | grep -i prowlarr | head -1)
  if [ -z "$c" ]; then echo "  skip  No Prowlarr app found. Specials still get sorted, just not looked for in packs."; return; fi
  cfg=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")
  # binhex's Prowlarr keeps its settings one folder deeper than its Sonarr and Radarr do
  if [ -f "$cfg/prowlarr/config.xml" ]; then cfg=$cfg/prowlarr/config.xml; else cfg=$cfg/config.xml; fi
  if [ ! -f "$cfg" ]; then echo "  PROBLEM  Couldn't find Prowlarr's settings file ($cfg)"; return; fi
  key=$(sed -n 's:.*<ApiKey>\(.*\)</ApiKey>.*:\1:p' "$cfg" | head -1)
  port=$(sed -n 's:.*<Port>\(.*\)</Port>.*:\1:p' "$cfg" | head -1)
  base=$(sed -n 's:.*<UrlBase>\(.*\)</UrlBase>.*:\1:p' "$cfg" | head -1)
  [ -n "$port" ] || port=9696
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port$base" "http://$HOST_IP:$port$base" ${ipaddr:+"http://$ipaddr:$port$base"}; do
    if curl -fs -m 5 -H "X-Api-Key: $key" "$u/api/v1/system/status" >/dev/null; then
      printf 'PROWLARR_URL=%s\nPROWLARR_KEY=%s\n' "$u" "$key" >>"$TOOLS_ENV"
      echo "  ok  $c ($u)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but couldn't reach it on port $port. Send this output to Claude."
}
find_prowlarr

say "Connecting Lidarr (for music requests)"
# Same idea as Sonarr and Radarr, plus where Lidarr sees the Music folder (like /data/Music)
find_lidarr() {
  local c cfg key port base ipaddr u where
  c=$(docker ps -a --format '{{.Names}}' | grep -i lidarr | head -1)
  if [ -z "$c" ]; then echo "  skip  No Lidarr app found yet. Install it with the music setup steps, then run this again."; return; fi
  cfg=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")/config.xml
  if [ ! -f "$cfg" ]; then echo "  PROBLEM  Couldn't find Lidarr's settings file ($cfg). Open Lidarr once, then run this again."; return; fi
  key=$(sed -n 's:.*<ApiKey>\(.*\)</ApiKey>.*:\1:p' "$cfg" | head -1)
  port=$(sed -n 's:.*<Port>\(.*\)</Port>.*:\1:p' "$cfg" | head -1)
  base=$(sed -n 's:.*<UrlBase>\(.*\)</UrlBase>.*:\1:p' "$cfg" | head -1)
  [ -n "$port" ] || port=8686
  # Lidarr's folder for Homelab/Media (or Homelab/Media/Music itself)
  where=$(docker inspect -f '{{range .Mounts}}{{.Source}}={{.Destination}}{{"\n"}}{{end}}' "$c" | while IFS='=' read -r src dst; do
    src=${src%/}
    case "$src" in
      "$MEDIA/Music") echo "$dst" ;;
      "$MEDIA") echo "${dst%/}/Music" ;;
    esac
  done | head -1)
  if [ -z "$where" ]; then
    echo "  PROBLEM  Lidarr can't see Homelab/Media. In Lidarr's Docker settings add a path: Container /data, Host $MEDIA. Then run this again."
    return
  fi
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port$base" "http://$HOST_IP:$port$base" ${ipaddr:+"http://$ipaddr:$port$base"}; do
    if curl -fs -m 5 -H "X-Api-Key: $key" "$u/api/v1/system/status" >/dev/null; then
      printf 'LIDARR_URL=%s\nLIDARR_KEY=%s\nLIDARR_MUSIC=%s\n' "$u" "$key" "$where" >>"$TOOLS_ENV"
      echo "  ok  $c ($u, music in $where)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but couldn't reach it on port $port. Send this output to Claude."
}
find_lidarr
# Optional: a Spotify app key reads Spotify playlists longer than 100 songs (see the music setup steps)
MUSIC_ENV=$APP/music.env
[ -f "$MUSIC_ENV" ] || : >"$MUSIC_ENV"
chmod 600 "$MUSIC_ENV"

say "Connecting Chaptarr (for asking for books in Glowfin)"
find_chaptarr() {
  local c cfg key port base ipaddr u
  c=$(docker ps -a --format '{{.Names}}' | grep -i chaptarr | head -1)
  if [ -z "$c" ]; then echo "  skip  No Chaptarr app found yet. Set it up with the Chaptarr steps, then run this again."; return; fi
  cfg=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")/config.xml
  [ -f "$cfg" ] || cfg=/mnt/user/appdata/chaptarr/config.xml
  if [ ! -f "$cfg" ]; then echo "  PROBLEM  Couldn't find Chaptarr's settings file. Open Chaptarr once in the browser, then run this again."; return; fi
  key=$(sed -n 's:.*<ApiKey>\(.*\)</ApiKey>.*:\1:p' "$cfg" | head -1)
  port=$(sed -n 's:.*<Port>\(.*\)</Port>.*:\1:p' "$cfg" | head -1)
  base=$(sed -n 's:.*<UrlBase>\(.*\)</UrlBase>.*:\1:p' "$cfg" | head -1)
  [ -n "$port" ] || port=8789
  if [ -z "$key" ]; then echo "  PROBLEM  Chaptarr has no API key in its settings file yet. Open Chaptarr once, then run this again."; return; fi
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port$base" "http://$HOST_IP:$port$base" ${ipaddr:+"http://$ipaddr:$port$base"}; do
    if curl -fs -m 8 -H "X-Api-Key: $key" "$u/api/v1/system/status" >/dev/null; then
      printf 'CHAPTARR_URL=%s\nCHAPTARR_KEY=%s\n' "$u" "$key" >>"$TOOLS_ENV"
      echo "  ok  $c ($u)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but it didn't answer on port $port. Send this output to Claude."
}
find_chaptarr

say "Connecting Bazarr (for \"Find better subtitles\" in the player)"
find_bazarr() {
  local c dir cfg key port base ipaddr u
  c=$(docker ps -a --format '{{.Names}}' | grep -i bazarr | head -1)
  if [ -z "$c" ]; then echo "  skip  No Bazarr app found. Find better subtitles stays off."; return; fi
  dir=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")
  [ -n "$dir" ] || dir=/mnt/user/appdata/bazarr
  for cfg in "$dir/config/config.yaml" "$dir/config.yaml" "$dir/config/config.ini" "$dir/config.ini"; do [ -f "$cfg" ] && break; done
  if [ ! -f "$cfg" ]; then echo "  PROBLEM  Couldn't find Bazarr's settings file. Open Bazarr once in the browser, then run this again."; return; fi
  # The key sits under "auth:" (newer Bazarr, config.yaml) or "[auth]" (older, config.ini)
  key=$(awk '/^\[?auth\]?:?[[:space:]]*$/{a=1;next} /^(\[|[A-Za-z_]+:[[:space:]]*$)/{a=0} a && /apikey/{sub(/.*apikey[[:space:]]*[:=][[:space:]]*/,""); gsub(/["\047[:space:]]/,""); print; exit}' "$cfg")
  port=$(awk '/^\[?general\]?:?[[:space:]]*$/{a=1;next} /^(\[|[A-Za-z_]+:[[:space:]]*$)/{a=0} a && /^[[:space:]]*port[[:space:]]*[:=]/{sub(/.*[:=][[:space:]]*/,""); gsub(/["\047[:space:]]/,""); print; exit}' "$cfg")
  base=$(awk '/^\[?general\]?:?[[:space:]]*$/{a=1;next} /^(\[|[A-Za-z_]+:[[:space:]]*$)/{a=0} a && /base_url/{sub(/.*base_url[[:space:]]*[:=][[:space:]]*/,""); gsub(/["\047[:space:]]/,""); print; exit}' "$cfg")
  [ -n "$port" ] || port=6767
  base=${base%/}
  if [ -z "$key" ]; then echo "  PROBLEM  Bazarr has no API key in its settings yet. Open Bazarr once, then run this again."; return; fi
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port$base" "http://$HOST_IP:$port$base" ${ipaddr:+"http://$ipaddr:$port$base"}; do
    if curl -fs -m 8 -H "X-API-KEY: $key" "$u/api/system/status" >/dev/null; then
      printf 'BAZARR_URL=%s\nBAZARR_KEY=%s\n' "$u" "$key" >>"$TOOLS_ENV"
      echo "  ok  $c ($u)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but it didn't answer on port $port. Send this output to Claude."
}
find_bazarr

say "Connecting Scrutiny (drive health on the Server page)"
find_scrutiny() {
  local c port ipaddr u
  c=$(docker ps -a --format '{{.Names}}' | grep -i scrutiny | head -1)
  if [ -z "$c" ]; then echo "  skip  No Scrutiny app found. Install it from Apps (the Scrutiny steps), then run this again."; return; fi
  # The port Unraid gave Scrutiny's web page (8080 inside the app)
  port=$(docker inspect -f '{{range $p, $b := .HostConfig.PortBindings}}{{if eq $p "8080/tcp"}}{{(index $b 0).HostPort}}{{end}}{{end}}' "$c")
  [ -n "$port" ] || port=8080
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port" "http://$HOST_IP:$port" ${ipaddr:+"http://$ipaddr:8080"}; do
    if curl -fs -m 8 "$u/api/health" >/dev/null; then
      printf 'SCRUTINY_URL=%s\n' "$u" >>"$TOOLS_ENV"
      echo "  ok  $c ($u)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but it didn't answer on port $port. Send this output to Claude."
}
find_scrutiny

say "Connecting slskd (Soulseek, for single songs Lidarr can't find)"
SLSK_DL=/mnt/user/appdata/benflix-music/no-slskd
# Glowfin's slskd key gets the "readwrite" role in slskd.yml (slskd reads the file again by itself, no restart),
# so Soulseek downloads work. A copy of the file from before is kept as slskd.yml.before-glowfin.
slsk_can_download() {
  local yml=$1 key=$2 tmp
  [ -f "$yml" ] || return 0
  tmp=$(mktemp)
  # Two reads of the file: the first finds the key's own block (its role line can sit before or after the key),
  # the second writes it with exactly one "role: readwrite" right after the key (never a second role line).
  awk -v want="$key" '
    function ind(s) { match(s, /^ */); return RLENGTH }
    function blank(s) { return s !~ /[^ ]/ || s ~ /^ *#/ }
    FNR == NR {
      line[FNR] = $0; n = FNR
      if (blank($0)) next
      if (!inside) { if ($0 ~ /^ *api_keys:/) { inside = 1; top = ind($0) } next }
      if (ind($0) <= top) inside = 0
      if (inside && !at && $0 ~ /^ *key:/) { k = $2; gsub(/["\047]/, "", k); if (k == want) { at = FNR; kind = ind($0) } }
      next
    }
    FNR == 1 && at {
      s = at; while (s > 1 && (blank(line[s-1]) || ind(line[s-1]) >= kind)) s--
      e = at; while (e < n && (blank(line[e+1]) || ind(line[e+1]) >= kind)) e++
      roles = 0; good = 0
      for (i = s; i <= e; i++) if (!blank(line[i]) && ind(line[i]) == kind && line[i] ~ /^ *role:/) {
        roles++; r = line[i]; sub(/^ *role: */, "", r); sub(/ *#.*/, "", r); gsub(/["\047 ]/, "", r); r = tolower(r)
        if (r == "readwrite" || r == "administrator") good++
        drop[i] = 1
      }
      if (roles == 1 && good == 1) { delete drop; at = 0 }
    }
    {
      if (FNR in drop) next
      print
      if (at && FNR == at) printf "%*srole: readwrite\n", kind, ""
    }' "$yml" "$yml" >"$tmp"
  if [ -s "$tmp" ] && ! cmp -s "$tmp" "$yml"; then
    [ -f "$yml.before-glowfin" ] || cp -p "$yml" "$yml.before-glowfin"
    cat "$tmp" >"$yml"
    echo "  ok  slskd's key can now download (role set to readwrite in slskd.yml)"
  fi
  rm -f "$tmp"
}

find_slskd() {
  local c app yml key port dl src dst u ipaddr typed
  c=$(docker ps -a --format '{{.Names}}' | grep -i slskd | head -1)
  if [ -z "$c" ]; then echo "  skip  No slskd app found. That's fine: music then only comes through Lidarr."; return; fi
  app=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/app"}}{{.Source}}{{end}}{{end}}' "$c")
  yml="$app/slskd.yml"
  # An API key in slskd's settings that can download (readwrite or admin before read-only ones), or the one typed here last time.
  # slskd treats a key with no role as read-only (Ben 2026-11-26: Soulseek kept saying the key "can only look").
  key=$(sed -n '/api_keys:/,/^[^ ]/p' "$yml" 2>/dev/null | awk '
    /^ *key:/ { k=$2; gsub(/["\047]/, "", k); keys[++n]=k; role[n]="" }
    /^ *role:/ { r=$2; gsub(/["\047]/, "", r); role[n]=tolower(r) }
    END { for (i=1;i<=n;i++) if (role[i]=="readwrite" || role[i]=="administrator") { print keys[i]; exit } if (n) print keys[1] }')
  [ -n "$key" ] && slsk_can_download "$yml" "$key"
  [ -n "$key" ] || key=$(sed -n 's/^SLSKD_KEY=//p' "$MUSIC_ENV" | head -1)
  if [ -z "$key" ]; then
    printf "  slskd's API key (in SoulSync's settings, or slskd.yml), or just press Enter to skip: "
    read -r typed </dev/tty
    key=$typed
  fi
  if [ -z "$key" ]; then echo "  skip  No slskd API key, so Soulseek stays off. See the music setup steps."; return; fi
  port=$(sed -n '/^web:/,/^[^ ]/p' "$yml" 2>/dev/null | sed -n 's/^ *port: *\([0-9]*\).*/\1/p' | head -1)
  [ -n "$port" ] || port=5030
  # slskd's download folder, as a folder on Tower
  dl=$(sed -n '/^directories:/,/^[^ ]/p' "$yml" 2>/dev/null | sed -n 's/^ *downloads: *["'\'']*\([^"'\'']*\).*/\1/p' | head -1)
  [ -n "$dl" ] || dl=/app/downloads
  SLSK_DL=""
  local best=0
  while IFS='=' read -r src dst; do
    [ -n "$dst" ] || continue
    # The most exact folder wins (like /app/downloads over /app)
    case "$dl/" in "${dst%/}/"*) if [ ${#dst} -gt "$best" ]; then best=${#dst}; SLSK_DL="${src%/}${dl#"${dst%/}"}"; fi ;; esac
  done < <(docker inspect -f '{{range .Mounts}}{{.Source}}={{.Destination}}{{"\n"}}{{end}}' "$c")
  if [ -z "$SLSK_DL" ] || [ ! -d "$SLSK_DL" ]; then
    echo "  PROBLEM  Couldn't find slskd's download folder on Tower ($dl). Send this output to Claude."
    SLSK_DL=/mnt/user/appdata/benflix-music/no-slskd
    return
  fi
  ipaddr=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$c" | awk '{print $1}')
  for u in "http://127.0.0.1:$port" "http://$HOST_IP:$port" ${ipaddr:+"http://$ipaddr:$port"}; do
    if curl -fs -m 5 -H "X-API-Key: $key" "$u/api/v0/application" >/dev/null; then
      sed -i '/^SLSKD_/d' "$MUSIC_ENV"
      printf 'SLSKD_URL=%s\nSLSKD_KEY=%s\n' "$u" "$key" >>"$MUSIC_ENV"
      echo "  ok  $c ($u, downloads in $SLSK_DL)"
      return
    fi
  done
  echo "  PROBLEM  Found $c but it didn't answer on port $port with that key. Check the key, then run this again."
  sed -i '/^SLSKD_KEY=/d' "$MUSIC_ENV"
  [ -n "$typed" ] && printf 'SLSKD_KEY=%s\n' "$typed" >>"$MUSIC_ENV"
}
find_slskd
mkdir -p "$SLSK_DL"
# The nightly safety copy (Ben 2026-11-21) goes next to the Media folder, on the big drives, not on the drive Tower runs from
BACKUPS="$(dirname "$MEDIA")/Backups/Glowfin"
mkdir -p "$BACKUPS" && chown nobody:users "$(dirname "$BACKUPS")" "$BACKUPS" 2>/dev/null

say "Starting the helper (benflix-games on port 8097)"
# The helper's tools (ffmpeg and friends) are baked into a small image once, so a restart takes seconds instead of
# downloading them again for a minute or two while Benflix in the browser can't load. If that can't be made
# (no internet), the plain image installs them on start like before.
HELPER_IMAGE=benflix-helper:4
HELPER_TOOLS="mkvtoolnix ffmpeg chromaprint 7zip tesseract-ocr tesseract-ocr-data-eng tzdata"
# Batch list 1 (D1): the helper runs on Tower's own clock, so "night" jobs really run at night (it used UTC before)
TOWER_TZ=$(sed -n 's/^timeZone="\{0,1\}\([^"]*\)"\{0,1\}$/\1/p' /boot/config/ident.cfg 2>/dev/null | head -n1)
[ -n "$TOWER_TZ" ] || TOWER_TZ=$(readlink /etc/localtime 2>/dev/null | sed -n 's|.*/zoneinfo/||p')
[ -n "$TOWER_TZ" ] || TOWER_TZ=$(cat /etc/timezone 2>/dev/null)
case "$TOWER_TZ" in */*|UTC) ;; *) TOWER_TZ=;; esac
TZ_ARGS=""
[ -n "$TOWER_TZ" ] && TZ_ARGS="-e TZ=$TOWER_TZ" && echo "  ok  the helper uses Tower's clock ($TOWER_TZ)"
[ -z "$TOWER_TZ" ] && [ -f /etc/localtime ] && TZ_ARGS="$TZ_ARGS -v /etc/localtime:/etc/localtime:ro"
if ! docker image inspect "$HELPER_IMAGE" >/dev/null 2>&1; then
  printf 'FROM python:3.12-alpine\nRUN apk add --no-cache %s\n' "$HELPER_TOOLS" | docker build -q -t "$HELPER_IMAGE" - >/dev/null 2>&1 \
    && echo "  ok  made the helper's image (only needed once)"
fi
docker image inspect "$HELPER_IMAGE" >/dev/null 2>&1 || HELPER_IMAGE=python:3.12-alpine
# Batch list 2 (H1): the helper keeps app logs small and watches how full docker.img is
DOCKERLOGS_ARGS=""
[ -d /var/lib/docker/containers ] && DOCKERLOGS_ARGS="-v /var/lib/docker/containers:/dockerlogs:rw"
# New and updated apps also get Docker's own log limit (Unraid's Settings > Docker log rotation, 50 MB)
if [ -f /boot/config/docker.cfg ] && ! grep -q '^DOCKER_LOG_ROTATION="yes"' /boot/config/docker.cfg; then
  sed -i '/^DOCKER_LOG_ROTATION=/d;/^DOCKER_LOG_SIZE=/d;/^DOCKER_LOG_FILES=/d' /boot/config/docker.cfg
  printf 'DOCKER_LOG_ROTATION="yes"\nDOCKER_LOG_SIZE="50m"\nDOCKER_LOG_FILES="1"\n' >> /boot/config/docker.cfg
  echo "  ok  app logs are kept under 50 MB (Unraid's Docker log rotation turned on)"
fi
start_helper() {
  # Game streaming (benflix-stream.sh): the control file and the notes between the helper and a running game
  mkdir -p /tmp/glowfin-stream
  # 4 GB memory limit (2026-12-04): if the helper ever runs away (its ffmpeg jobs count too), Docker restarts just the
  # helper instead of the whole of Tower running short. It normally uses far less.
  # Docker warns that Unraid can't limit swap as well. The memory limit still works, so only that line is hidden.
  docker rm -f benflix-games >/dev/null 2>&1
  docker run -d --name benflix-games --restart unless-stopped --network host --memory=4g \
    --env-file "$ENV" --env-file "$TOOLS_ENV" --env-file "$MUSIC_ENV" $TZ_ARGS -e LC_ALL=C.UTF-8 -e ROMM_URL=http://127.0.0.1:8095 -e JELLYFIN_URL="$JF" \
    -v "$APP:/app:ro" -v "$ROMS:/ROMs:ro" -v "$BIOS:/bios:ro" -v "$SAVES:/saves:rw" \
    -v /var/run/docker.sock:/var/run/docker.sock -v "$MEDIA:/media:rw" -v "$TRACKS:/tracks:rw" -v "$LIVETV:/livetv:rw" -v "$SKIPS:/skips:rw" -v "$MUSICDATA:/musicdata:rw" -v "$BOOKSDATA:/booksdata:rw" -v "$SLSK_DL:/slskd:rw" -v /mnt/user/appdata:/appdata:ro -v "$BACKUPS:/backups:rw" -v "$HEALTH:/towerhealth:rw" -v /tmp/glowfin-stream:/streamrun:rw $DOCKERLOGS_ARGS \
    "$HELPER_IMAGE" sh -c "[ -d /usr/share/zoneinfo/America ] && command -v tesseract >/dev/null || apk add --no-cache $HELPER_TOOLS >/dev/null 2>&1 || echo 'Track or skip tools missing (no internet?)'; exec python -u /app/benflix-games-helper.py" \
    2> >(grep -v '^WARNING: Your kernel does not support swap limit capabilities' >&2) >/dev/null && sleep 5
  # The first start also installs ffmpeg for the skip times, which can take a minute or two
  for _ in $(seq 1 30); do curl -fs -m 5 http://127.0.0.1:8097/health | grep -q local_play && break; sleep 5; done
}
start_helper
if ! curl -fs -m 5 http://127.0.0.1:8097/health | grep -q local_play && [ -f "$GOOD/benflix-games-helper.py" ]; then
  echo "  PROBLEM  The new helper didn't start, so Tower went back to the one that worked. Send this output to Claude. Its log:"
  docker logs --tail 20 benflix-games 2>&1
  rm -rf "$APP/.rejected"; mkdir -p "$APP/.rejected"; cp "$APP"/*.py "$APP/.rejected"/
  cp "$GOOD"/*.py "$APP"/
  start_helper
fi
if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"server_tools": true'; then echo "  ok  http://$HOST_IP:8097 (games + Server page tools)"
  if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"web_app": true'; then
    echo "  ok  Glowfin in a web browser: open http://$HOST_IP:8097 on any computer at home. Everyone signs in with their own Glowfin name."
  else echo "  PROBLEM  The web version didn't load. Send this output to Claude."; fi
elif curl -fs -m 5 http://127.0.0.1:8097/health | grep -q local_play; then echo "  ok  http://$HOST_IP:8097 (games only: the Server page tools didn't load)"; else
  echo "  PROBLEM  The helper didn't start. Its log:"
  docker logs --tail 20 benflix-games 2>&1
  exit 1
fi

say "BIOS files"
have() {
  if find "$BIOS" -iname "$1" 2>/dev/null | grep -q .; then echo "  ok       $2"; else echo "  missing  $2 -> put $1 in \\\\TOWER\\Homelab\\Games\\bios"; fi
}
have "scph5501.bin" "PlayStation 1 (scph5501.bin or scph1001.bin; most games still work without it)"
have "gba_bios.bin" "Game Boy Advance (optional)"

say "Skip intro and credits"
if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"skips": true'; then
  echo "  ok  Tower now works out where each episode's intro and credits are."
  echo "      A season is checked the first time someone plays it (about a minute), and every"
  echo "      other season overnight. Progress: http://$HOST_IP:8097/api/skips/status (needs sign-in)"
else
  echo "  PROBLEM  The skip times tools (ffmpeg and fpcalc) didn't install. Send this output to Claude."
fi

say "Music"
if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"music": true'; then
  if grep -q LIDARR_URL "$TOOLS_ENV"; then
    echo "  ok  Ask for music in Glowfin > Requests > Music (only you can)."
  else
    echo "  ok  Music is on, but Lidarr isn't connected yet (see above)."
  fi
  if grep -q SLSKD_URL "$MUSIC_ENV"; then echo "  ok  Soulseek finds single songs Lidarr can't."; fi
  echo "      Drop music files in \\\\TOWER\\Homelab\\Media\\Music Drop and they sort themselves into Music."
else
  echo "  PROBLEM  Music didn't load in the helper. Send this output to Claude."
fi

say "Books"
if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"books": true'; then
  echo "  ok  The Books door reads Homelab/Media/Books, Audiobooks and Manga."
  if grep -q CHAPTARR_URL "$TOOLS_ENV"; then echo "  ok  Asking for books goes to Chaptarr."; else echo "  PROBLEM  Asking for books is off until Chaptarr is found (see Connecting Chaptarr above)."; fi
  echo "      Manga: one folder per series (Manga/Series Name/), with .cbz files or picture folders inside."
else
  echo "  PROBLEM  Books didn't load in the helper. Send this output to Claude."
fi

say "Free Live TV"
if curl -fs -m 5 http://127.0.0.1:8097/health | grep -q '"live_tv": true'; then
  echo "  ok  Making the channel list now (it checks every channel, so it takes about 15 minutes)."
  echo "      Then add these two links in Jellyfin > Dashboard > Live TV:"
  echo "      Tuner (M3U):   http://$HOST_IP:8097/livetv/channels.m3u"
  echo "      Guide (XMLTV): http://$HOST_IP:8097/livetv/guide.xml"
  echo "      Progress: http://$HOST_IP:8097/livetv/status"
else
  echo "  PROBLEM  Live TV didn't load in the helper. Send this output to Claude."
fi

say "Tower's address in Jellyfin's Live TV"
# After a move (new router, new home address) Jellyfin's Live TV links still point at the old address.
# This finds them in Jellyfin's settings file and swaps in Tower's address now. Nothing changes if they're right.
fix_livetv_links() {
  local c dir f
  c=$(docker ps -a --format '{{.Names}}' | grep -i jellyfin | head -1)
  if [ -z "$c" ]; then echo "  skip  No Jellyfin app found."; return; fi
  dir=$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$c")
  f=$(find "$dir" -maxdepth 3 -name livetv.xml 2>/dev/null | head -1)
  if [ -z "$f" ]; then echo "  skip  Live TV isn't set up in Jellyfin yet."; return; fi
  if ! grep -Eq "http://[0-9.]+:8097/livetv/" "$f"; then echo "  ok  Jellyfin's Live TV links don't use an address that can go stale."; return; fi
  if ! grep -Eo "http://[0-9.]+:8097/livetv/" "$f" | grep -vq "^http://$HOST_IP:8097/"; then
    echo "  ok  Jellyfin's Live TV links already use $HOST_IP"; return
  fi
  echo "  Jellyfin's Live TV links use an old address. Changing them to $HOST_IP (Jellyfin restarts, about 30 seconds)."
  cp "$f" "$f.before-move"
  docker stop "$c" >/dev/null
  sed -i -E "s#http://[0-9.]+:8097/livetv/#http://$HOST_IP:8097/livetv/#g" "$f"
  docker start "$c" >/dev/null
  echo "  ok  Done. Jellyfin's Live TV now uses http://$HOST_IP:8097/livetv/ (old file kept as $(basename "$f").before-move)"
}
fix_livetv_links

say "The address Jellyfin tells TVs"
# Jellyfin can be told to always say "I'm at <address>" (JELLYFIN_PublishedServerUrl). After a move that old
# address sends TVs to the wrong place on "Is this your server?", so warn when it isn't Tower's address now.
check_published() {
  local c pub h
  c=$(docker ps -a --format '{{.Names}}' | grep -i jellyfin | head -1)
  [ -n "$c" ] || return
  pub=$(docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' "$c" | sed -n 's/^JELLYFIN_PublishedServerUrl=//p' | head -1)
  if [ -z "$pub" ]; then echo "  ok  Jellyfin works out its own address."; return; fi
  h=${pub#*://}
  h=${h%%[:/]*}
  case "$h" in
    "$HOST_IP" | *[a-zA-Z]*) echo "  ok  Jellyfin tells TVs: $pub" ;;
    *) echo "  PROBLEM  Jellyfin tells TVs it's at $pub, but Tower is at $HOST_IP now."
       echo "           Docker tab > Jellyfin > Edit > JELLYFIN_PublishedServerUrl = http://$HOST_IP:8096 > Apply." ;;
  esac
}
check_published

say "Keeping Tower up to date by itself"
# Every hour Tower checks GitHub for a newer helper and runs this command again by itself when there is one,
# so nobody has to paste it after an update. It lives on the USB stick, so it survives restarts.
install_autosetup() {
  local cron=/boot/config/plugins/dynamix/benflix-autosetup.cron line
  line="23 * * * * /bin/bash /boot/config/benflix/autosetup.sh >/dev/null 2>&1"
  # Remember this copy of the command, so the hourly check only runs it again when GitHub has a newer one
  curl -fsSL "$RAW/benflix-games-helper-setup.sh" -o "$APP/setup-last.sh" 2>/dev/null
  if ! mkdir -p /boot/config/benflix || ! curl -fsSL "$RAW/benflix-autosetup.sh" -o /boot/config/benflix/autosetup.sh; then
    echo "  PROBLEM  Couldn't save the hourly update check. Run this command again later."
    return
  fi
  if command -v update_cron >/dev/null 2>&1 && mkdir -p "$(dirname "$cron")"; then
    printf '# Benflix: check GitHub for helper updates every hour\n%s\n' "$line" >"$cron"
    update_cron
  else
    (crontab -l 2>/dev/null | grep -v benflix/autosetup.sh; echo "$line") | crontab -
  fi
  echo "  ok  Tower checks for helper updates every hour and installs them by itself."
  echo "      You won't need to run this command again after updates. What it did: $APP/autosetup.log"
}
install_autosetup

# Game streaming's own start-up check (only there once Ben turned streaming on with benflix-stream.sh) stays up to date
STREAMING=/boot/config/glowfin/benflix-stream.sh
if [ -f "$STREAMING" ]; then
  say "Game streaming"
  if curl -fsSL --retry 3 "$RAW/benflix-stream.sh" -o "$STREAMING.new" && bash -n "$STREAMING.new" && grep -q 'glowfin-stream' "$STREAMING.new"; then
    mv "$STREAMING.new" "$STREAMING"
    echo "  ok"
  else
    rm -f "$STREAMING.new"
    echo "  ok  (kept the copy it has)"
  fi
fi

say "Tower health (black box, crash check, freeze timer)"
if [ -f "$APP/benflix-health.sh" ]; then
  bash "$APP/benflix-health.sh" install
  echo "      Glowfin > Server > Tower > What happened lately shows it. The first readings arrive within a minute."
else
  echo "  PROBLEM  Tower health didn't download. Run this command again."
fi

echo
echo "All done. Open Glowfin > Games on your TV or phone and press a game."
echo "The Server page (My Glowfin > Server) now shows your apps, downloads and how busy Tower is."
echo "Glowfin in a web browser: http://$HOST_IP:8097 (it updates itself every hour)."
