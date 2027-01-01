#!/bin/bash
# Benflix: keeps Tower's helper up to date by itself, so nobody has to run the setup command after an update.
# The setup command puts this on Unraid's USB stick (/boot/config/benflix/autosetup.sh) and asks Unraid's
# scheduler to run it every hour. Each time it looks at the newest helper files on GitHub, and only when
# something changed (the setup command itself or any helper file) does it run the setup command, the same
# way Ben would, with nobody typing. Nothing changes and nothing restarts when everything is already current.
# Silent (Ben 2026-11-15): it never updates while anyone is watching or using Benflix. It waits until Jellyfin
# is playing nothing and the helper hasn't been used for 15 minutes, checking again every hour.
#
# It also keeps Recyclarr's settings (Sonarr/Radarr scoring) in step with GitHub and syncs them,
# and keeps Harbor on its newest build.
#
# What it did last: /mnt/user/appdata/benflix-games/autosetup.log (and autosetup-last.txt, the full output).
# To turn it off: delete /boot/config/plugins/dynamix/benflix-autosetup.cron and run update_cron.

RAW=https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server
APP=/mnt/user/appdata/benflix-games
LOG=$APP/autosetup.log
TMP=/tmp/benflix-autosetup

# Only one at a time
exec 9>/tmp/benflix-autosetup.lock
flock -n 9 || exit 0
# Unraid's drives first (2027-01-01): a folder made under /mnt/user before Unraid has mounted it lands in memory,
# Unraid then can't put the real one there, and Docker starts empty. So wait for it.
mountpoint -q /mnt/user 2>/dev/null || exit 0
# The very first setup has to be done by hand (it asks for the RomM login)
[ -f "$APP/helper.env" ] || exit 0

note() {
  echo "$(date '+%Y-%m-%d %H:%M') $1" >>"$LOG"
  # Keep the log short
  tail -n 200 "$LOG" >"$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG"
}

rm -rf "$TMP"
mkdir -p "$TMP"

# This check keeps itself current too (Ben 2026-12-08): a newer copy on GitHub replaces the one on the USB stick
# and runs straight away, so a fix to the update rules never needs the setup command typed by hand.
if [ -z "$BENFLIX_AUTOSETUP_FRESH" ] && curl -fsSL -m 60 "$RAW/benflix-autosetup.sh" -o "$TMP/autosetup-new.sh" &&
  grep -q "keeps Tower's helper up to date" "$TMP/autosetup-new.sh" && bash -n "$TMP/autosetup-new.sh" &&
  ! cmp -s "$TMP/autosetup-new.sh" "$0"; then
  if cp "$TMP/autosetup-new.sh" "$0.new" && mv "$0.new" "$0"; then
    note "The hourly update check updated itself"
    exec 9>&-
    BENFLIX_AUTOSETUP_FRESH=1 exec /bin/bash "$0"
  fi
fi

# Tdarr's small helper on the USB stick (2027-01-01): it updates itself too, but only while Tdarr is running, and a
# fix to it mustn't wait for that.
WATCH=/boot/config/benflix/tdarr-watch.sh
if [ -f "$WATCH" ] && curl -fsSL -m 60 "$RAW/tdarr/tdarr-watch.sh" -o "$TMP/tdarr-watch.sh" &&
  grep -q "small helper for Tdarr on Tower" "$TMP/tdarr-watch.sh" && bash -n "$TMP/tdarr-watch.sh" &&
  ! cmp -s "$TMP/tdarr-watch.sh" "$WATCH"; then
  cp "$TMP/tdarr-watch.sh" "$WATCH.new" && mv "$WATCH.new" "$WATCH" && note "Tdarr's helper on the USB stick updated"
fi

# Recyclarr (Sonarr and Radarr scoring, Ben 2026-11-16): new settings on GitHub are synced straight away.
# A sync only changes download scores, so it never bothers anyone watching and doesn't wait.
RC=/mnt/user/appdata/recyclarr
if [ -f "$RC/recyclarr.yml" ] && docker ps --format '{{.Names}}' | grep -qx recyclarr &&
  curl -fsSL -m 60 "$RAW/recyclarr/files.txt" -o "$TMP/recyclarr-files.txt"; then
  changed=""
  while read -r f; do
    [ -n "$f" ] || continue
    dest="$RC/${f/#custom-formats\//benflix-cfs/}"
    curl -fsSL -m 60 "$RAW/recyclarr/$f" -o "$TMP/rc-file" || { changed=""; break; }
    if ! cmp -s "$TMP/rc-file" "$dest"; then
      mkdir -p "$(dirname "$dest")" && cp "$TMP/rc-file" "$dest" && changed="yes"
    fi
  done <"$TMP/recyclarr-files.txt"
  if [ -n "$changed" ]; then
    chown -R 99:100 "$RC"
    if docker exec recyclarr recyclarr sync >"$RC/sync-last.txt" 2>&1; then
      note "Recyclarr: new settings from GitHub synced to Sonarr and Radarr"
    else
      note "Recyclarr: PROBLEM syncing the new settings. See $RC/sync-last.txt"
    fi
  fi
fi

# Harbor (Ben 2026-11-21): when a newer Harbor has been built on GitHub, Tower puts it in by itself, the same
# way the install command would, keeping the mode, port and media folder Harbor already runs with.
# Harbor being away for a few seconds never interrupts anyone watching, so this doesn't wait.
if docker ps -a --format '{{.Names}}' | grep -qx harbor; then
  h_img=$(docker inspect harbor --format '{{.Config.Image}}' 2>/dev/null)
  h_mode=$(docker inspect harbor --format '{{index .Config.Labels "harbor.mode"}}' 2>/dev/null)
  h_port=$(docker port harbor 2>/dev/null | sed -n 's/.*:\([0-9][0-9]*\)$/\1/p' | head -n1)
  h_media=$(docker inspect harbor --format '{{range .Mounts}}{{if eq .Destination "/data"}}{{.Source}}{{end}}{{end}}' 2>/dev/null)
  case "$h_img:$h_mode" in
  ghcr.io/thebenpsych/harbor:*:watch | ghcr.io/thebenpsych/harbor:*:full)
    if docker pull -q "$h_img" >/dev/null 2>&1; then
      h_have=$(docker inspect harbor --format '{{.Image}}' 2>/dev/null)
      h_new=$(docker image inspect "$h_img" --format '{{.Id}}' 2>/dev/null)
      if [ -n "$h_new" ] && [ -n "$h_have" ] && [ "$h_have" != "$h_new" ] &&
        curl -fsSL -m 60 https://raw.githubusercontent.com/TheBenPsych/HolyArrs/main/deploy/harbor/harbor-install.sh -o "$TMP/harbor-install.sh" &&
        grep -q "Harbor install" "$TMP/harbor-install.sh"; then
        note "Updating Angler (a newer build is ready)"
        if HARBOR_MODE="$h_mode" HARBOR_PORT="${h_port:-6262}" HARBOR_MEDIA="$h_media" HARBOR_IMAGE="$h_img" \
          bash "$TMP/harbor-install.sh" </dev/null >"$APP/harbor-update-last.txt" 2>&1; then
          note "  ok  Angler updated itself"
        else
          note "  PROBLEM  Angler's update didn't finish. See harbor-update-last.txt"
        fi
      fi
    fi
    ;;
  esac
fi

# No internet or GitHub is down: try again next hour
curl -fsSL -m 60 "$RAW/benflix-games-helper-setup.sh" -o "$TMP/setup.sh" || exit 0
grep -q "All done" "$TMP/setup.sh" || exit 0

why=""
if ! cmp -s "$TMP/setup.sh" "$APP/setup-last.sh"; then
  why="the setup command changed"
else
  files=$(sed -n 's/^for f in \(benflix-games-helper\.py[^;]*\); do$/\1/p' "$TMP/setup.sh" | head -1)
  [ -n "$files" ] || exit 0
  for f in $files; do
    curl -fsSL -m 60 "$RAW/$f" -o "$TMP/$f" || exit 0
    # (a new helper Tower already tried and turned down is left alone until GitHub has a newer one)
    if ! cmp -s "$TMP/$f" "$APP/$f" && ! cmp -s "$TMP/$f" "$APP/.rejected/$f"; then
      why="$f changed"
      break
    fi
  done
fi
[ -n "$why" ] || { rm -f "$APP/update-waiting-since"; exit 0; }

# Never while someone is watching: try again next hour. But a TV, phone or browser left open keeps talking to
# the helper all day, so "Glowfin was used" alone can't hold an update back for ever (Ben 2026-12-08: Tower
# skipped every update for a whole day). After 3 hours of waiting the update goes in anyway, as long as nothing
# is playing in Jellyfin; the helper restarts in a few seconds and the apps carry on.
WAITED=$APP/update-waiting-since
[ -f "$WAITED" ] || date +%s >"$WAITED"
waited=$(($(date +%s) - $(cat "$WAITED" 2>/dev/null || date +%s)))
long=""
[ "$waited" -ge 10800 ] && long="yes"
answer=$(curl -fs -m 20 http://127.0.0.1:8097/busy 2>/dev/null)
if [ -n "$answer" ]; then
  if ! echo "$answer" | grep -q '"busy": false'; then
    why_busy=$(echo "$answer" | sed -n 's/.*"why": "\([^"]*\)".*/\1/p')
    if [ -z "$long" ] || echo "$why_busy" | grep -q "playing"; then
      note "Update waiting: $why_busy"
      exit 0
    fi
    note "Waited $((waited / 3600)) hours ($why_busy), but nothing is playing, so updating now"
  fi
  # Jellyfin couldn't be asked (Ben hasn't opened Benflix since Tower started): only in the middle of the night
  if [ -z "$long" ] && echo "$answer" | grep -q '"jellyfin": false'; then
    hour=$(date +%-H)
    if [ "$hour" -lt 3 ] || [ "$hour" -ge 6 ]; then
      note "Update waiting for the night (can't see if anyone is watching)"
      exit 0
    fi
  fi
elif curl -fs -m 10 http://127.0.0.1:8097/health >/dev/null 2>&1; then
  # An older helper that can't say yet: only in the middle of the night
  hour=$(date +%-H)
  if [ -z "$long" ] && { [ "$hour" -lt 3 ] || [ "$hour" -ge 6 ]; }; then
    note "Update waiting for the night"
    exit 0
  fi
fi
rm -f "$WAITED"

# The drives may have been stopped while this was looking
mountpoint -q /mnt/user 2>/dev/null || exit 0
note "Updating Tower's helper ($why)"
if bash "$TMP/setup.sh" </dev/null >"$APP/autosetup-last.txt" 2>&1; then
  note "  ok  done"
else
  note "  PROBLEM  the setup command didn't finish. See autosetup-last.txt"
fi
# Remembered even when it failed, so a broken update doesn't restart the helper every hour
cp "$TMP/setup.sh" "$APP/setup-last.sh"
rm -rf "$TMP"
