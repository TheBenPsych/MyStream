#!/bin/bash
# Glowfin Tower health (Ben's picks, 2026-11-22). Runs on Tower itself (not in a Docker app), so it keeps working while
# the drives are stopped and can see the hardware directly. Read-only, apart from the three things Ben switched on:
#   * Black box: a reading every 10 seconds (temperatures, Arc load and power, memory, UPS, what's busy), saved with
#     fsync so it survives a crash. Lives in appdata/benflix-health (7 days kept), or in /tmp while the drives are stopped.
#   * Crash check: at each start it works out whether the last stop was clean. If not, it notes the crash on the USB
#     stick (boots.jsonl), tells Ben through Unraid's notifications (email when that's set up in Unraid), and
#     (when every drive is there) starts the drives after 3 minutes so Glowfin comes back by itself.
#   * Freeze timer: the board's own watchdog (iTCO_wdt). A tiny loop pats it every 20 seconds; if Tower freezes hard,
#     the loop stops and the board restarts Tower after 3 minutes. A clean shutdown switches it off first.
# Settings (on/off) live on the USB stick in /boot/config/benflix/health/settings.cfg; Glowfin's Server page writes them.
#
#   health.sh run      every minute from cron (benflix-health.cron)
#   health.sh stop     from /boot/config/stop on a clean shutdown
#   health.sh pinger   the freeze timer's loop (started by run)
#   health.sh install  copies itself to the USB stick and sets up cron + the shutdown hook (the setup command calls it)

FLASH=/boot/config/benflix/health
BB=/mnt/user/appdata/benflix-health
TMPD=/tmp/benflix-health
SELF=/boot/config/benflix/health.sh
PIDF=/var/run/benflix-watchdog.pid
VAR=/var/local/emhttp/var.ini
NOTIFY=/usr/local/emhttp/webGui/scripts/notify

mkdir -p "$FLASH" "$TMPD" 2>/dev/null

setting() { # setting <name> <default>
  local v
  v=$(sed -n "s/^$1=//p" "$FLASH/settings.cfg" 2>/dev/null | tail -1)
  echo "${v:-$2}"
}
var() { sed -n "s/^$1=\"\{0,1\}\([^\"]*\)\"\{0,1\}$/\1/p" "$VAR" 2>/dev/null | head -1; }
note() { echo "$(date '+%F %T') $*" >>"$TMPD/health.log"; }
tell() { # tell <alert|warning|normal> <subject> <words>
  [ -x "$NOTIFY" ] && "$NOTIFY" -e "Glowfin Tower health" -s "$2" -d "$3" -i "$1" -l "/Main" >/dev/null 2>&1
  note "told Ben: $2"
}
num() { case "$1" in '' | *[!0-9.-]*) echo null ;; *) echo "$1" ;; esac; }
jstr() { printf '"%s"' "$(printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g' | tr -d '\n\r\t')"; }
hwmon() { # hwmon <name> -> its folder
  local h
  for h in /sys/class/hwmon/hwmon*; do [ "$(cat "$h/name" 2>/dev/null)" = "$1" ] && { echo "$h"; return; }; done
}
milli() { [ -r "$1" ] && awk '{printf "%d", $1/1000}' "$1" 2>/dev/null; }
boot_id() { cat /proc/sys/kernel/random/boot_id 2>/dev/null; }
# Where the black box goes: appdata on a fast pool (like /mnt/cache) when there is one, so a reading every 10 seconds
# never keeps a hard drive spinning. Empty while the drives are stopped (then /tmp is used).
bb_dir() {
  local p
  for p in /mnt/*/appdata; do
    case "$p" in /mnt/user/* | /mnt/user0/* | /mnt/disk[0-9]*/* | /mnt/remotes/* | /mnt/addons/* | /mnt/rootshare/* | /mnt/disks/*) continue ;; esac
    mountpoint -q "${p%/appdata}" 2>/dev/null && mkdir -p "$p/benflix-health" 2>/dev/null && { echo "$p/benflix-health"; return; }
  done
  mountpoint -q /mnt/user 2>/dev/null && mkdir -p "$BB" 2>/dev/null && echo "$BB"
}
booted_at() { echo $(($(date +%s) - $(cut -d. -f1 /proc/uptime))); }

# --------------------------------------------------------------------------- crash check (once per start)

boot_check() {
  [ -f "$TMPD/booted" ] && return
  local bid prev_bid prev_at clean bert log_end prevlog now_at
  bid=$(boot_id)
  now_at=$(booted_at)
  read -r prev_bid prev_at <"$FLASH/boot-current" 2>/dev/null
  if [ -n "$prev_bid" ] && [ "$prev_bid" != "$bid" ]; then
    clean=0
    grep -q "^$prev_bid" "$FLASH/clean-stop" 2>/dev/null && clean=1
    prevlog=/boot/logs/syslog-previous
    log_end=null
    # The log Unraid saved on the USB stick before this start, when it belongs to the last run
    if [ -f "$prevlog" ] && [ "$(stat -c %Y "$prevlog")" -ge "${prev_at:-0}" ]; then
      [ "$clean" = 0 ] && tail -n 40 "$prevlog" | grep -Eqi "Switching to runlevel: [06]|shutting down for system|shutdown\[[0-9]+\]|rc\.(0|6)|Stopping .*(array|services)|unmounting|powerdown" && clean=1
      log_end=$(date -d "$(tail -n 1 "$prevlog" | cut -c1-15)" +%s 2>/dev/null || echo null)
    fi
    bert=0
    dmesg 2>/dev/null | grep -q "BERT: \[Hardware Error\]" && bert=1
    printf '{"boot":%s,"prev_boot":%s,"clean":%s,"bert":%s,"log_end":%s}\n' "$now_at" "$(num "$prev_at")" "$clean" "$bert" "$(num "$log_end")" >>"$FLASH/boots.jsonl"
    tail -n 200 "$FLASH/boots.jsonl" >"$FLASH/boots.tmp" && mv "$FLASH/boots.tmp" "$FLASH/boots.jsonl"
    if [ "$clean" = 0 ]; then
      touch "$TMPD/crashed"
      note "the last stop wasn't clean (board's crash record: $bert)"
      if [ "$(setting crashnote on)" = on ]; then
        tell alert "Tower restarted after a crash" "Tower stopped without shutting down and has started again. Glowfin's Server page > Tower > What happened lately shows the last minute before it."
      fi
    fi
  fi
  echo "$bid $now_at" >"$FLASH/boot-current"
  rm -f "$FLASH/clean-stop"
  touch "$TMPD/booted"
}

# After a crash Unraid leaves the drives stopped. Start them when every drive is there, 3 minutes after the start.
drives_after_crash() {
  [ -f "$TMPD/crashed" ] && [ ! -f "$TMPD/drives-done" ] || return
  [ "$(cut -d. -f1 /proc/uptime)" -ge 180 ] || return
  local state missing disabled invalid
  state=$(var mdState)
  if [ "$state" = STARTED ]; then touch "$TMPD/drives-done"; return; fi
  [ "$state" = STOPPED ] || { [ -n "$state" ] && touch "$TMPD/drives-done" && tell warning "Tower's drives are stopped" "Unraid says the drives are '$state', so Glowfin left them alone. Open Unraid > Main to look."; return; }
  missing=$(var mdNumMissing); disabled=$(var mdNumDisabled); invalid=$(var mdNumInvalid)
  touch "$TMPD/drives-done"
  if [ "$(setting autostart on)" = on ] && [ "$missing" = 0 ] && [ "$disabled" = 0 ] && [ "$invalid" = 0 ] && [ -x /usr/local/sbin/emcmd ]; then
    note "starting the drives after the crash"
    if /usr/local/sbin/emcmd cmdStart=Start >/dev/null 2>&1; then
      echo "$(date +%s)" >"$TMPD/drives-started"
      tell normal "Tower started its drives again" "After the crash every drive was there, so Glowfin started them. Unraid may run a parity check now, that's normal."
    else
      tell warning "Tower's drives are stopped" "Glowfin tried to start them after the crash and Unraid said no. Open Unraid > Main and press Start."
    fi
  else
    tell warning "Tower's drives are stopped" "After the crash the drives didn't start by themselves. Open Unraid > Main (http://$(hostname -i 2>/dev/null | awk '{print $1}'):8080/Main) and press Start."
  fi
}

# --------------------------------------------------------------------------- log space guard
# Unraid keeps its logs (/var/log) in a small 128 MB RAM area. When one message repeats over and over it fills up,
# and then Unraid and its apps start acting up (Ben's dashboard showed "Log filesystem 100%", 2026-12-09).
# Once a minute: give the area more room (512 MB of RAM, back to normal on restart), and if it still gets very full,
# empty the old rotated logs and trim the biggest file to its last part. Tells Ben once every 6 hours, naming the file.
log_guard() {
  local size pct big f mb
  read -r size pct <<<"$(df -Pk /var/log 2>/dev/null | awk 'NR==2 {gsub("%","",$5); print $2, $5}')"
  [ -n "$pct" ] || return
  if [ "${size:-0}" -lt 500000 ] && [ "$pct" -ge 50 ]; then
    mount -o remount,size=512m /var/log 2>/dev/null && note "log space was $pct% full, gave it 512 MB"
    read -r size pct <<<"$(df -Pk /var/log 2>/dev/null | awk 'NR==2 {gsub("%","",$5); print $2, $5}')"
  fi
  echo "$pct $((size / 1024))" >"$TMPD/logspace"
  [ "${pct:-0}" -ge 80 ] || return
  big=$(find /var/log -xdev -type f -size +1M -printf '%s %p\n' 2>/dev/null | sort -rn | head -3 | awk '{printf "%s (%d MB) ", $2, $1/1048576}')
  # Old rotated copies first (syslog.1, *.gz ...): nothing reads them
  find /var/log -xdev -type f \( -name '*.[0-9]' -o -name '*.gz' -o -name '*.old' \) -delete 2>/dev/null
  # Then the biggest file, keeping its last 2 MB so the newest lines stay readable (the USB stick has its own syslog copy)
  read -r pct <<<"$(df -Pk /var/log 2>/dev/null | awk 'NR==2 {gsub("%","",$5); print $5}')"
  if [ "${pct:-0}" -ge 80 ]; then
    f=$(find /var/log -xdev -type f -size +20M -printf '%s %p\n' 2>/dev/null | sort -rn | head -1 | cut -d' ' -f2-)
    if [ -n "$f" ]; then
      mb=$(($(stat -c %s "$f") / 1048576))
      tail -c 2097152 "$f" >"$TMPD/logtrim" 2>/dev/null && cat "$TMPD/logtrim" >"$f" && rm -f "$TMPD/logtrim"
      note "log space $pct% full, trimmed $f ($mb MB)"
    fi
  fi
  if [ -z "$(find "$TMPD/logfull" -mmin -360 2>/dev/null)" ]; then
    touch "$TMPD/logfull"
    tell warning "Tower's log space was nearly full" "Glowfin made room so Unraid keeps working. Biggest: ${big:-unknown}. Ask Claude to look at what keeps writing there."
  fi
}

# --------------------------------------------------------------------------- freeze timer

wd_running() { [ -f "$PIDF" ] && kill -0 "$(cat "$PIDF")" 2>/dev/null; }

watchdog_check() {
  if [ "$(setting watchdog on)" = on ]; then
    wd_running && { echo running >"$TMPD/wd"; return; }
    [ -c /dev/watchdog ] || modprobe iTCO_wdt heartbeat=180 nowayout=0 >>"$TMPD/wd.err" 2>&1
    sleep 1
    # A timer shorter than a minute could restart Tower during a slow moment, so it stays off then
    if [ -c /dev/watchdog ] && [ "$(cat /sys/class/watchdog/watchdog0/timeout 2>/dev/null || echo 0)" -ge 60 ]; then
      setsid nohup /bin/bash "$SELF" pinger >/dev/null 2>&1 </dev/null &
      sleep 1
      if wd_running; then echo running >"$TMPD/wd"; note "freeze timer on"; else echo unavailable >"$TMPD/wd"; fi
    else
      echo unavailable >"$TMPD/wd"
    fi
  else
    if wd_running; then kill -TERM "$(cat "$PIDF")" 2>/dev/null; note "freeze timer off"; fi
    echo off >"$TMPD/wd"
  fi
}

pinger() {
  wd_running && exit 0
  echo $$ >"$PIDF"
  echo -1000 >/proc/$$/oom_score_adj 2>/dev/null
  exec 3>/dev/watchdog || { rm -f "$PIDF"; exit 1; }
  # "V" before closing tells the board's timer to stop, so a clean stop never turns into a restart
  trap 'printf V >&3; exec 3>&-; rm -f "$PIDF"; exit 0' TERM INT HUP
  while :; do
    printf . >&3
    sleep 20 &
    wait $!
  done
}

# --------------------------------------------------------------------------- black box

sample() { # sample <first of the minute? 1|0>
  local now dir f cpu idle total pcpu=null pmem load ct at af ap=null ag=null nt bt ups=null lv=null ul=null ff mv par apps=null
  local h e pe pt a c top
  now=$(date +%s)
  read -r _ a b c d e g h2 _ </proc/stat
  total=$((a + b + c + d + e + g + h2)); idle=$((d + e))
  if read -r pt pi <"$TMPD/cpu" 2>/dev/null && [ "$total" -gt "${pt:-0}" ]; then
    pcpu=$((100 - 100 * (idle - pi) / (total - pt)))
  fi
  echo "$total $idle" >"$TMPD/cpu"
  pmem=$(awk '/^MemTotal:/{t=$2} /^MemAvailable:/{a=$2} END{if(t) printf "%d", 100-100*a/t}' /proc/meminfo)
  load=$(cut -d' ' -f1 /proc/loadavg)
  h=$(hwmon coretemp); ct=$(milli "$h/temp1_input")
  h=$(hwmon i915); at=$(milli "$h/temp1_input"); af=$(cat "$h/fan1_input" 2>/dev/null)
  if [ -r "$h/energy1_input" ]; then
    e=$(cat "$h/energy1_input")
    if read -r pe ptime <"$TMPD/energy" 2>/dev/null && [ "$now" -gt "${ptime:-0}" ] && [ "$e" -ge "${pe:-0}" ]; then
      ap=$(((e - pe) / (now - ptime) / 1000000))
    fi
    echo "$e $now" >"$TMPD/energy"
  fi
  for c in /sys/class/drm/card[0-9]*; do
    [ -d "$c/device/hwmon" ] || continue
    a=$(cat "$c/gt_act_freq_mhz" 2>/dev/null || cat "$c/gt/gt0/rps_act_freq_mhz" 2>/dev/null)
    top=$(cat "$c/gt_RP0_freq_mhz" 2>/dev/null || cat "$c/gt/gt0/rps_RP0_freq_mhz" 2>/dev/null)
    [ -n "$a" ] && [ "${top:-0}" -gt 0 ] && ag=$((100 * a / top))
    break
  done
  nt=$(for h in /sys/class/hwmon/hwmon*; do [ "$(cat "$h/name" 2>/dev/null)" = nvme ] && milli "$h/temp1_input" && echo; done | sort -n | tail -1)
  h=$(hwmon nct6798); [ -n "$h" ] || h=$(for x in /sys/class/hwmon/hwmon*; do case "$(cat "$x/name" 2>/dev/null)" in nct*|it87*) echo "$x"; break ;; esac; done)
  bt=$(milli "$h/temp1_input")
  if command -v apcaccess >/dev/null 2>&1; then
    read -r ups lv ul <<<"$(apcaccess status 2>/dev/null | awk -F': *' '/^STATUS/{s=$2} /^LINEV/{v=$2+0} /^LOADPCT/{l=$2+0} END{gsub(/ +$/,"",s); gsub(/ /,"_",s); print (s==""?"-":s), v, l}')"
    [ "$ups" = "-" ] && { ups=""; lv=null; ul=null; }
  fi
  ff=$(pgrep -c ffmpeg 2>/dev/null); ff=${ff:-0}
  mv=0; pgrep -f "sbin/mover" >/dev/null 2>&1 && mv=1
  par=0; [ "$(var mdResyncPos)" != "" ] && [ "$(var mdResyncPos)" != 0 ] && par=1
  if [ "$1" = 1 ] && [ -S /var/run/docker.sock ]; then
    apps=$(timeout 8 docker stats --no-stream --format '{{.Name}} {{.CPUPerc}}' 2>/dev/null | sed 's/%$//' | sort -k2 -rn | head -3 | awk '{printf "%s%s %d%%", (NR>1?", ":""), $1, $2}')
    apps=$(jstr "$apps")
  fi
  dir=$(bb_dir); [ -n "$dir" ] || dir=$TMPD
  f="$dir/blackbox-$(date +%F).jsonl"
  printf '{"t":%s,"cpu":%s,"mem":%s,"load":%s,"ct":%s,"at":%s,"af":%s,"ap":%s,"ag":%s,"nt":%s,"bt":%s,"ups":%s,"lv":%s,"ul":%s,"ff":%s,"mv":%s,"par":%s,"apps":%s}\n' \
    "$now" "$(num "$pcpu")" "$(num "$pmem")" "$(num "$load")" "$(num "$ct")" "$(num "$at")" "$(num "$af")" "$(num "$ap")" "$(num "$ag")" "$(num "$nt")" "$(num "$bt")" \
    "$([ -n "$ups" ] && [ "$ups" != null ] && jstr "$ups" || echo null)" "$(num "$lv")" "$(num "$ul")" "$ff" "$mv" "$par" "$apps" >>"$f"
  sync "$f" 2>/dev/null
  # Too hot? One message an hour at most
  if [ "$(setting hotnote on)" = on ]; then
    local hot=""
    [ "${ct:-0}" -ge 85 ] 2>/dev/null && hot="the processor is at ${ct}°C"
    [ "${at:-0}" -ge 90 ] 2>/dev/null && hot="the Arc is at ${at}°C"
    [ "${nt:-0}" -ge 75 ] 2>/dev/null && hot="an NVMe drive is at ${nt}°C"
    if [ -n "$hot" ] && [ -z "$(find "$TMPD/hot" -mmin -60 2>/dev/null)" ]; then
      touch "$TMPD/hot"
      tell warning "Tower is running hot" "Right now $hot. Check the fans and that nothing blocks the air."
    fi
  fi
}

# Which app ran out of memory, and whether it hit its own limit or Tower ran out. One entry per app and stopped
# program: "app|program|times|own|cap MB|last kill (epoch)" joined with ";". Worked out again only when a new kill
# shows up in the log, so the minute job doesn't ask Docker every minute.
oom_apps() {
  local log=$1 n ids
  local -A caps
  n=$(grep -c 'oom-kill:constraint' "$log" 2>/dev/null)
  [ "${n:-0}" -gt 0 ] || { rm -f "$TMPD/oom"; return; }
  # Work it out again when there's a new kill, or hourly while an app's name couldn't be found (Docker busy or
  # not answering the first time, 2026-11-27: the report said "Tower itself" for Tdarr's kills)
  if [ "$(sed -n 1p "$TMPD/oom" 2>/dev/null)" != "$n" ] ||
    { sed -n 2p "$TMPD/oom" | grep -qE '(^|;)(\?|Tower)\|[^|]*\|[0-9]+\|own' && [ -n "$(find "$TMPD/oom" -mmin +60 2>/dev/null)" ]; }; then
    ids=$(timeout 20 /usr/bin/docker ps -a --no-trunc --format '{{.ID}} {{.Names}}' 2>/dev/null || timeout 20 docker ps -a --no-trunc --format '{{.ID}} {{.Names}}' 2>/dev/null)
    {
      echo "$n"
      grep -h 'oom-kill:constraint' "$log" 2>/dev/null | while read -r ln; do
        local c t id name when cap=0
        c=$(echo "$ln" | grep -oE 'constraint=[A-Z_]+' | cut -d= -f2)
        t=$(echo "$ln" | grep -oE ',task=[^,]+' | cut -d= -f2)
        id=$(echo "$ln" | grep -oE 'task_memcg=[^,]*' | grep -oE '[0-9a-f]{64}' | head -1)
        name=""; [ -n "$id" ] && name=$(echo "$ids" | awk -v i="$id" '$1==i{print $2; exit}')
        # An app that's gone or was re-made has a new ID; Docker may still know the old one
        [ -z "$name" ] && [ -n "$id" ] && name=$(timeout 5 docker inspect -f '{{.Name}}' "$id" 2>/dev/null | tr -d /)
        if [ -n "$name" ] && [ -z "${caps[$name]}" ]; then
          caps[$name]=$(( $(timeout 5 docker inspect -f '{{.HostConfig.Memory}}' "$name" 2>/dev/null || echo 0) / 1048576 ))
        fi
        [ -n "$name" ] && cap=${caps[$name]:-0}
        when=$(date -d "$(echo "$ln" | cut -c1-15)" +%s 2>/dev/null || echo 0)
        [ -z "$name" ] && [ "$c" = CONSTRAINT_MEMCG ] && name="?"
        echo "${name:-Tower}|${t:-?}|$([ "$c" = CONSTRAINT_MEMCG ] && echo own || echo all)|$cap|$when"
      done | awk -F'|' '{k=$1"|"$2"|"$3"|"$4; n[k]++; if($5>l[k]) l[k]=$5} END{for(k in n) print n[k]"|"k"|"l[k]}' | sort -t'|' -k1,1 -rn |
        awk -F'|' '{printf "%s%s|%s|%s|%s|%s|%s", (NR>1?";":""), $2, $3, $1, $4, $5, $6} END{print ""}'
    } >"$TMPD/oom.tmp" && mv "$TMPD/oom.tmp" "$TMPD/oom"
  fi
  sed -n 2p "$TMPD/oom"
}

# Everything Glowfin's Health page needs that only Tower itself can see, once a minute
status() {
  local dir errors dimms board bios cpu link cap ups_model hc=0 oom_apps
  dir=$(bb_dir); [ -n "$dir" ] || return
  if [ ! -f "$TMPD/hw" ]; then
    {
      echo "board=$(dmidecode -s baseboard-product-name 2>/dev/null | head -1)"
      echo "bios=$(dmidecode -s bios-version 2>/dev/null | head -1)"
      echo "cpu=$(grep -m1 'model name' /proc/cpuinfo | sed 's/.*: //; s/  */ /g')"
      echo "dimms=$(dmidecode -t 17 2>/dev/null | awk -F': ' '/^\tSize:/{s=$2} /^\tPart Number:/{p=$2; gsub(/ +$/,"",p)} /^\tConfigured Memory Speed:/{c=$2} /^$/{if(s!="" && s!~/No Module/){printf "%s%s|%s|%s", (n++?";":""), s, c, p} s="";p="";c=""}')"
      echo "ups_model=$(apcaccess status 2>/dev/null | sed -n 's/^MODEL *: *//p' | sed 's/ *$//')"
    } >"$TMPD/hw"
  fi
  board=$(sed -n 's/^board=//p' "$TMPD/hw"); bios=$(sed -n 's/^bios=//p' "$TMPD/hw"); cpu=$(sed -n 's/^cpu=//p' "$TMPD/hw")
  dimms=$(sed -n 's/^dimms=//p' "$TMPD/hw"); ups_model=$(sed -n 's/^ups_model=//p' "$TMPD/hw")
  link=$(lspci -vv -s 00:01.0 2>/dev/null | sed -n 's/.*LnkSta:[^S]*Speed \([^,]*\), Width \([^ ,]*\).*/\1 \2/p' | head -1)
  cap=$(lspci -vv -s 00:01.0 2>/dev/null | sed -n 's/.*LnkCap:.*Speed \([^,]*\), Width \([^ ,]*\).*/\1 \2/p' | head -1)
  [ -f /boot/config/plugins/user.scripts/scripts/healthcheck/script ] && hc=1
  local log=/var/log/syslog
  errors=$(printf '"mce":%s,"aer_arc":%s,"aer_other":%s,"gpu":%s,"oom":%s,"disk":%s' \
    "$(grep -ciE 'mce: \[Hardware Error\]|Machine check events logged|Machine Check Exception' "$log" 2>/dev/null)" \
    "$(grep -E 'AER: (Corrected|Uncorrected|Multiple)|PCIe Bus Error' "$log" 2>/dev/null | grep -cE '0000:00:01\.0|0000:0[1-3]:00')" \
    "$(grep -E 'AER: (Corrected|Uncorrected|Multiple)|PCIe Bus Error' "$log" 2>/dev/null | grep -cvE '0000:00:01\.0|0000:0[1-3]:00')" \
    "$(grep -ciE 'i915 .*(GPU HANG|GPU reset|Resetting|\*ERROR\*)' "$log" 2>/dev/null)" \
    "$(grep -c 'invoked oom-killer' "$log" 2>/dev/null)" \
    "$(grep -ciE 'I/O error|ata[0-9.]+: (exception|hard resetting)|nvme.*(timeout|resetting)' "$log" 2>/dev/null)")
  oom_apps=$(oom_apps "$log")
  printf '{"t":%s,"tz":"%s","boot":%s,"array":%s,"bert":%s,"errors":{%s},"oom_apps":%s,"board":%s,"bios":%s,"cpu":%s,"dimms":%s,"link":%s,"link_cap":%s,"ups_model":%s,"wd":%s,"hc":%s,"crashed":%s,"drives_started":%s,"cpuw":%s,"logspace":%s,"settings":{"watchdog":%s,"autostart":%s,"crashnote":%s,"hotnote":%s,"cpulimit":%s}}\n' \
    "$(date +%s)" "$(date +%z)" "$(booted_at)" "$(jstr "$(var mdState)")" "$(dmesg 2>/dev/null | grep -q 'BERT: \[Hardware Error\]' && echo 1 || echo 0)" "$errors" "$(jstr "$oom_apps")" \
    "$(jstr "$board")" "$(jstr "$bios")" "$(jstr "$cpu")" "$(jstr "$dimms")" "$(jstr "$link")" "$(jstr "$cap")" "$(jstr "$ups_model")" \
    "$(jstr "$(cat "$TMPD/wd" 2>/dev/null)")" "$hc" "$([ -f "$TMPD/crashed" ] && echo 1 || echo 0)" "$(num "$(cat "$TMPD/drives-started" 2>/dev/null)")" \
    "$(jstr "$(cat "$TMPD/cpuw" 2>/dev/null)")" \
    "$(jstr "$(cat "$TMPD/logspace" 2>/dev/null)")" \
    "$(jstr "$(setting watchdog on)")" "$(jstr "$(setting autostart on)")" "$(jstr "$(setting crashnote on)")" "$(jstr "$(setting hotnote on)")" "$(jstr "$(setting cpulimit on)")" >"$dir/status.tmp" \
    && mv "$dir/status.tmp" "$dir/status.json"
  # A copy of the crash list where the helper can read it (the USB stick's own copy is the real one)
  cp "$FLASH/boots.jsonl" "$dir/boots.jsonl" 2>/dev/null
  # Seven days of black box is plenty
  [ "$(date +%M)" = 05 ] && find "$dir" -maxdepth 1 -name 'blackbox-*.jsonl' -mtime +7 -delete 2>/dev/null
  # Settings Glowfin asked for (the helper can't write to the USB stick, so it leaves them here)
  if [ -f "$dir/settings.want" ]; then
    grep -E '^(watchdog|autostart|crashnote|hotnote|cpulimit)=(on|off)$' "$dir/settings.want" >"$FLASH/settings.cfg.tmp" && mv "$FLASH/settings.cfg.tmp" "$FLASH/settings.cfg"
    rm -f "$dir/settings.want"
    watchdog_check
    power_check
  fi
}

# Processor power limit (Ben 2026-11-26). The board lets the i5-11500 draw about 200-250 W for as long as it likes,
# so long night jobs (Tdarr + Jellyfin's scans together) pushed it to 98°C. Intel's own limits for this chip are
# 65 W for long jobs and 154 W for short bursts (about 28 seconds), which keeps it cool and only makes long
# processor-heavy jobs a little slower; videos still play the same (the Arc does that work). "Off" puts the
# board's own numbers back. The numbers the board had are kept on the USB stick (rapl-original).
CPU_LONG_W=65
CPU_SHORT_W=154
rapl_zones() { ls -d /sys/class/powercap/intel-rapl:0 /sys/class/powercap/intel-rapl-mmio:0 2>/dev/null; }
rapl_get() { # rapl_get <zone> <long_term|short_term> -> limit in microwatts
  local c
  for c in "$1"/constraint_*_name; do
    [ "$(cat "$c" 2>/dev/null)" = "$2" ] && { cat "${c%_name}_power_limit_uw" 2>/dev/null; return; }
  done
}
rapl_set() { # rapl_set <zone> <long_term|short_term> <microwatts>
  local c
  for c in "$1"/constraint_*_name; do
    if [ "$(cat "$c" 2>/dev/null)" = "$2" ]; then
      [ "$(cat "${c%_name}_power_limit_uw" 2>/dev/null)" = "$3" ] || echo "$3" >"${c%_name}_power_limit_uw" 2>/dev/null
      return
    fi
  done
}
power_check() {
  local z key want_l want_s orig
  orig=$FLASH/rapl-original
  for z in $(rapl_zones); do
    key=$(basename "$z")
    if ! grep -q "^$key " "$orig" 2>/dev/null; then
      echo "$key $(rapl_get "$z" long_term) $(rapl_get "$z" short_term)" >>"$orig"
    fi
    if [ "$(setting cpulimit on)" = on ]; then
      want_l=$((CPU_LONG_W * 1000000)); want_s=$((CPU_SHORT_W * 1000000))
    else
      read -r _ want_l want_s <<<"$(grep "^$key " "$orig" | head -1)"
    fi
    [ -n "$want_l" ] && rapl_set "$z" long_term "$want_l"
    [ -n "$want_s" ] && rapl_set "$z" short_term "$want_s"
  done
  z=$(rapl_zones | head -1)
  [ -n "$z" ] && echo "$(($(rapl_get "$z" long_term) / 1000000)) $(($(rapl_get "$z" short_term) / 1000000))" >"$TMPD/cpuw"
}

# --------------------------------------------------------------------------- Harbor's Tower page (2026-12-01)
# Harbor can't see Unraid or Docker, so once a minute this writes tower.json next to the black box: the drives
# (from Unraid's own disks.ini), the apps, how many app updates wait in Unraid (Ben presses Update himself; nothing
# here updates anything), and the parity check and mover times. Harbor's Restart / Start / Stop buttons leave a
# small ask file in Harbor's own config folder (tower-asks/<action>__<name>.want); it is done here only when the
# name is one of Tower's apps, and only restart, start or stop.

harbor_cfg() { # Harbor's config folder on Tower, or nothing
  local c
  if [ -f "$TMPD/harbor-cfg" ] && [ -z "$(find "$TMPD/harbor-cfg" -mmin +10 2>/dev/null)" ]; then
    cat "$TMPD/harbor-cfg"; return
  fi
  c=$(timeout 10 docker inspect harbor --format '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' 2>/dev/null)
  echo "$c" >"$TMPD/harbor-cfg"
  echo "$c"
}

harbor_mode() { # $1 = watch or full
  local img port media cur tmp
  cur=$(timeout 10 docker inspect harbor --format '{{index .Config.Labels "harbor.mode"}}' 2>/dev/null)
  [ "$cur" = "$1" ] && return
  img=$(timeout 10 docker inspect harbor --format '{{.Config.Image}}' 2>/dev/null)
  case "$img" in ghcr.io/thebenpsych/harbor:*) ;; *) return ;; esac
  port=$(timeout 10 docker port harbor 2>/dev/null | sed -n 's/.*:\([0-9][0-9]*\)$/\1/p' | head -n1)
  media=$(timeout 10 docker inspect harbor --format '{{range .Mounts}}{{if eq .Destination "/data"}}{{.Source}}{{end}}{{end}}' 2>/dev/null)
  tmp=$(mktemp -d) || return
  if curl -fsSL -m 60 https://raw.githubusercontent.com/TheBenPsych/HolyArrs/main/deploy/harbor/harbor-install.sh -o "$tmp/i.sh" &&
    grep -q "Harbor install" "$tmp/i.sh"; then
    if HARBOR_MODE="$1" HARBOR_PORT="${port:-6262}" HARBOR_MEDIA="$media" HARBOR_IMAGE="$img" \
      timeout 900 bash "$tmp/i.sh" </dev/null >"$tmp/out.txt" 2>&1; then
      note "Angler asked: set up again in $1 mode (ok=1)"
    else
      note "Angler asked: set up again in $1 mode (ok=0): $(tail -n 3 "$tmp/out.txt" | tr '\n' ' ')"
    fi
  fi
  rm -rf "$tmp"
}

recyclarr_point() { # $1 = radarr or sonarr, $2 = harbor or old (fixer 6: Recyclarr keeps the TRaSH rules in step in Harbor)
  local app=/mnt/user/appdata/recyclarr sec keep cfg key port ip
  sec=$app/secrets.yml; keep=$app/secrets-old-apps.yml
  [ -f "$sec" ] || return
  [ -f "$keep" ] || cp -p "$sec" "$keep"
  if [ "$2" = harbor ]; then
    cfg=$(harbor_cfg); key=$(head -n1 "$cfg/arr-key-$1" 2>/dev/null | tr -cd 'a-f0-9')
    port=$(timeout 10 docker port harbor 2>/dev/null | sed -n 's/.*:\([0-9][0-9]*\)$/\1/p' | head -n1)
    ip=$(sed -n "s:^$1_url\: http\://\([^:/]*\).*:\1:p" "$keep" | head -n1)
    [ -n "$key" ] && [ -n "$ip" ] || { note "Angler asked: Recyclarr to Angler for $1 (ok=0, no key yet)"; return; }
    grep -v "^$1_" "$sec" >"$sec.part"
    printf '%s_url: http://%s:%s/%s\n%s_key: %s\n' "$1" "$ip" "${port:-6262}" "$1" "$1" "$key" >>"$sec.part"
  else
    grep -v "^$1_" "$sec" >"$sec.part"
    grep "^$1_" "$keep" >>"$sec.part"
  fi
  chown 99:100 "$sec.part" 2>/dev/null; chmod 600 "$sec.part"; mv "$sec.part" "$sec"
  note "Angler asked: Recyclarr $1 to $2 (ok=1)"
  (timeout 600 docker exec recyclarr recyclarr sync >/dev/null 2>&1 &)
}

harbor_asks() {
  local cfg d f base action name names did=0
  [ -S /var/run/docker.sock ] || return
  cfg=$(harbor_cfg); [ -n "$cfg" ] && [ -d "$cfg/tower-asks" ] || return
  d="$cfg/tower-asks"
  for f in "$d"/*.want; do
    [ -f "$f" ] || continue
    base=$(basename "$f" .want); action=${base%%__*}; name=${base#*__}
    if [ -n "$(find "$f" -mmin +10 2>/dev/null)" ]; then rm -f "$f"; continue; fi
    rm -f "$f"
    if [ "$action" = copyoff ]; then
      printf '%s' "$name" | grep -Eq '^disk[0-9]{1,2}$' && copy_off "$name"
      did=1
      continue
    fi
    if [ "$action" = mode ]; then
      # The switch-over (fixer pick 3): Harbor asks to be set up again in full mode (its media folder writable) or
      # back in watch mode, the same way the install command does it, keeping its port, media folder and build.
      case "$name" in watch | full) harbor_mode "$name" ;; esac
      did=1
      continue
    fi
    if [ "$action" = recyclarr ]; then
      case "$name" in radarr-harbor | radarr-old | sonarr-harbor | sonarr-old) recyclarr_point "${name%-*}" "${name#*-}" ;; esac
      did=1
      continue
    fi
    case "$action" in restart | start | stop) ;; *) continue ;; esac
    printf '%s' "$name" | grep -Eq '^[A-Za-z0-9][A-Za-z0-9_.-]{0,80}$' || continue
    [ -n "$names" ] || names=$(timeout 20 docker ps -a --format '{{.Names}}' 2>/dev/null)
    printf '%s\n' "$names" | grep -qxF "$name" || continue
    [ "$name" = harbor ] && [ "$action" != restart ] && continue
    local ok=0
    case "$action" in
      restart) timeout 120 docker restart -t 15 "$name" >/dev/null 2>&1 && ok=1 ;;
      start) timeout 120 docker start "$name" >/dev/null 2>&1 && ok=1 ;;
      stop) timeout 120 docker stop -t 30 "$name" >/dev/null 2>&1 && ok=1 ;;
    esac
    note "Angler asked: $action $name (ok=$ok)"
    echo "$(date +%s)|$name|$action|$ok" >>"$TMPD/asks-done"
    did=1
  done
  [ -f "$TMPD/asks-done" ] && tail -n 20 "$TMPD/asks-done" >"$TMPD/asks-done.tmp" && mv "$TMPD/asks-done.tmp" "$TMPD/asks-done"
  [ "$did" = 1 ] && tower_file
}

# "What is on a failing drive" (Harbor): Harbor only sees /mnt/user, so once an hour the title folders on any data
# disk with read errors or a bad status are listed into on-disks.json beside tower.json. Only troubled disks are
# read, so healthy drives are never woken up for this.
troubled_disks() {
  awk '
    /^\[/ { if (n ~ /^disk[0-9]+$/ && (e + 0 > 0 || (s != "" && s != "DISK_OK"))) print n; n = $0; gsub(/[\[\]"]/, "", n); e = 0; s = ""; next }
    /^numErrors=/ { e = $0; sub(/^[^=]*=/, "", e); gsub(/"/, "", e) }
    /^status=/ { s = $0; sub(/^[^=]*=/, "", s); gsub(/"/, "", s) }
    END { if (n ~ /^disk[0-9]+$/ && (e + 0 > 0 || (s != "" && s != "DISK_OK"))) print n }' /var/local/emhttp/disks.ini 2>/dev/null
}

on_disks() {
  local dir d list first=1 out="{"
  dir=$(bb_dir); [ -n "$dir" ] || return
  [ -f "$dir/on-disks.json" ] && [ -z "$(find "$dir/on-disks.json" -mmin +60 2>/dev/null)" ] && return
  for d in $(troubled_disks); do
    [ -d "/mnt/$d/Homelab/Media" ] || continue
    list=$(cd "/mnt/$d/Homelab/Media" 2>/dev/null && timeout 60 find . -mindepth 2 -maxdepth 2 -type d 2>/dev/null | head -n 5000 | sed 's|^\./||' | while IFS= read -r l; do printf '%s,' "$(jstr "$l")"; done)
    [ "$first" = 1 ] || out="$out,"
    out="$out\"$d\":[${list%,}]"; first=0
  done
  printf '%s}\n' "$out" >"$dir/on-disks.tmp" && mv "$dir/on-disks.tmp" "$dir/on-disks.json"
}

# Harbor's "Copy it to another disk": copy a troubled disk's media folder to the healthy data disk with the most
# free room, in the background. Nothing is ever deleted; files already there are left alone. The state goes into
# tower.json (copy_off) so Harbor can show it.
copy_off() {
  local from=$1 to best=0 free need d name
  troubled_disks | grep -qxF "$from" || return
  [ -d "/mnt/$from/Homelab/Media" ] || return
  if [ -f "$TMPD/copyoff" ] && grep -q '"state":"running"' "$TMPD/copyoff" && pgrep -f "rsync .*/mnt/$from/Homelab/Media" >/dev/null; then return; fi
  need=$(du -sk "/mnt/$from/Homelab/Media" 2>/dev/null | awk '{print $1}')
  for d in $(awk '/^\[/ { n = $0; gsub(/[\[\]"]/, "", n) } /^fsFree=/ { f = $0; sub(/^[^=]*=/, "", f); gsub(/"/, "", f); if (n ~ /^disk[0-9]+$/) print n ":" f }' /var/local/emhttp/disks.ini 2>/dev/null); do
    name=${d%%:*}; free=${d#*:}
    [ "$name" = "$from" ] && continue
    troubled_disks | grep -qxF "$name" && continue
    case "$free" in '' | *[!0-9]*) continue ;; esac
    [ "$free" -gt "$best" ] && best=$free && to=$name
  done
  if [ -z "$to" ] || [ "$best" -lt $((${need:-0} + 52428800)) ]; then
    printf '{"disk":"%s","to":"%s","state":"no_room","t":%s}' "$from" "$to" "$(date +%s)" >"$TMPD/copyoff"
    note "Angler asked: copy off $from, but no healthy disk has room"
    return
  fi
  printf '{"disk":"%s","to":"%s","state":"running","t":%s}' "$from" "$to" "$(date +%s)" >"$TMPD/copyoff"
  note "Angler asked: copying $from to $to"
  (
    mkdir -p "/mnt/$to/Homelab/Media"
    if nice -n 19 ionice -c3 rsync -a --ignore-existing "/mnt/$from/Homelab/Media/" "/mnt/$to/Homelab/Media/" >>"$TMPD/health.log" 2>&1; then st=done; else st=failed; fi
    printf '{"disk":"%s","to":"%s","state":"%s","t":%s}' "$from" "$to" "$st" "$(date +%s)" >"$TMPD/copyoff"
    note "copy of $from to $to: $st"
  ) </dev/null >/dev/null 2>&1 &
}

tower_file() {
  local dir drives apps upd par parcron mover ver asks pl t outside updlog copyoff
  dir=$(bb_dir); [ -n "$dir" ] || return
  ver=$(sed -n 's/^version="\{0,1\}\([^"]*\)"\{0,1\}$/\1/p' /etc/unraid-version 2>/dev/null | head -1)
  drives=$(awk '
    function q(s) { gsub(/["\\]/, "", s); return "\"" s "\"" }
    function nm(s) { return (s ~ /^[0-9]+$/) ? s : 0 }
    function nn(s) { return (s ~ /^[0-9]+$/) ? s : "null" }
    function flush() {
      if (n != "") printf "%s{\"name\":%s,\"type\":%s,\"device\":%s,\"size_kb\":%s,\"fs_size_kb\":%s,\"fs_free_kb\":%s,\"temp\":%s,\"errors\":%s,\"status\":%s,\"color\":%s,\"rotational\":%s}", (c++ ? "," : ""), q(n), q(v["type"]), q(v["device"]), nm(v["size"]), nm(v["fsSize"]), nm(v["fsFree"]), nn(v["temp"]), nm(v["numErrors"]), q(v["status"]), q(v["color"]), nm(v["rotational"])
      split("", v); n = ""
    }
    /^\[/ { flush(); n = $0; gsub(/[\[\]"]/, "", n); next }
    /=/ { k = $0; sub(/=.*/, "", k); val = $0; sub(/^[^=]*=/, "", val); gsub(/^"|"$/, "", val); v[k] = val }
    END { flush() }' /var/local/emhttp/disks.ini 2>/dev/null)
  apps=""
  if [ -S /var/run/docker.sock ]; then
    apps=$(timeout 15 docker ps -a --format '{{.Names}}	{{.State}}	{{.Status}}	{{.Image}}' 2>/dev/null | awk -F'\t' '
      function q(s) { gsub(/["\\]/, "", s); return "\"" s "\"" }
      { printf "%s{\"name\":%s,\"state\":%s,\"status\":%s,\"image\":%s}", (NR > 1 ? "," : ""), q($1), q($2), q($3), q($4) }')
  fi
  upd=null
  [ -f /var/lib/docker/unraid-update-status.json ] && upd=$(grep -o '"status": *"false"' /var/lib/docker/unraid-update-status.json | wc -l)
  par=null
  pl=$(tail -n 1 /boot/config/parity-checks.log 2>/dev/null)
  if [ -n "$pl" ]; then
    t=$(date -d "$(echo "$pl" | cut -d'|' -f1)" +%s 2>/dev/null)
    [ -n "$t" ] && par=$(printf '{"last":%s,"secs":%s,"code":%s,"errors":%s}' "$t" "$(num "$(echo "$pl" | cut -d'|' -f2)")" "$(num "$(echo "$pl" | cut -d'|' -f4)")" "$(num "$(echo "$pl" | cut -d'|' -f5)")")
  fi
  parcron=$(grep -v '^#' /boot/config/plugins/dynamix/parity-check.cron 2>/dev/null | awk 'NF >= 5 {print $1, $2, $3, $4, $5; exit}')
  mover=$(sed -n 's/^shareMoverSchedule="\{0,1\}\([^"]*\)"\{0,1\}$/\1/p' /boot/config/share.cfg 2>/dev/null | head -1)
  asks=$(awk -F'|' '{printf "%s{\"t\":%s,\"name\":\"%s\",\"action\":\"%s\",\"ok\":%s}", (NR > 1 ? "," : ""), $1, $2, $3, ($4 == 1 ? "true" : "false")}' "$TMPD/asks-done" 2>/dev/null)
  # For Harbor's last two Tower alerts: the internet name Glowfin is reached by away from home (the helper learns
  # it), so Harbor can check it still points at the house, and the end of the hourly update log, so a failed
  # update shows on Harbor's Home.
  outside=$(sed -n 's/.*"internet": *\["\(https\{0,1\}:\/\/[A-Za-z0-9.-]*\)".*/\1/p' /mnt/user/appdata/benflix-skips/benflix-addresses.json 2>/dev/null | head -n1)
  copyoff=$(cat "$TMPD/copyoff" 2>/dev/null); [ -n "$copyoff" ] || copyoff=null
  updlog=$(tail -n 30 /mnt/user/appdata/benflix-games/autosetup.log 2>/dev/null | while IFS= read -r l; do printf '%s,' "$(jstr "$l")"; done)
  printf '{"t":%s,"unraid":%s,"drives":[%s],"apps":[%s],"updates":%s,"parity":%s,"parity_cron":%s,"mover_cron":%s,"asks_done":[%s],"outside":%s,"update_log":[%s],"copy_off":%s}\n' \
    "$(date +%s)" "$(jstr "$ver")" "$drives" "$apps" "$(num "$upd")" "$par" "$(jstr "$parcron")" "$(jstr "$mover")" "$asks" "$(jstr "$outside")" "${updlog%,}" "$copyoff" >"$dir/tower.tmp" \
    && mv "$dir/tower.tmp" "$dir/tower.json"
}

run() {
  exec 9>/tmp/benflix-health.lock
  flock -n 9 || exit 0
  local start i=0
  start=$(date +%s)
  boot_check
  watchdog_check
  drives_after_crash
  power_check
  log_guard
  while :; do
    sample $([ "$i" = 0 ] && echo 1 || echo 0)
    [ "$i" = 0 ] && status
    [ "$i" = 0 ] && tower_file
    [ "$i" = 1 ] && on_disks
    harbor_asks
    i=$((i + 1))
    [ $(($(date +%s) - start)) -ge 48 ] && break
    sleep 10
  done
}

stop() {
  echo "$(boot_id) $(date +%s)" >"$FLASH/clean-stop"
  sync "$FLASH/clean-stop" 2>/dev/null
  if wd_running; then kill -TERM "$(cat "$PIDF")" 2>/dev/null; sleep 1; fi
}

install() {
  mkdir -p /boot/config/benflix "$FLASH"
  [ "$0" -ef "$SELF" ] || cp "$0" "$SELF"
  local cron=/boot/config/plugins/dynamix/benflix-health.cron line hook
  line="* * * * * /bin/bash $SELF run >/dev/null 2>&1"
  if command -v update_cron >/dev/null 2>&1 && mkdir -p "$(dirname "$cron")"; then
    printf '# Glowfin: Tower health black box, crash check and freeze timer, every minute\n%s\n' "$line" >"$cron"
    update_cron
  else
    (crontab -l 2>/dev/null | grep -v benflix/health.sh; echo "$line") | crontab -
  fi
  # A clean shutdown says so (and switches the freeze timer off) before Tower stops
  hook="[ -f $SELF ] && /bin/bash $SELF stop # Glowfin Tower health"
  [ -f /boot/config/stop ] || printf '#!/bin/bash\n' >/boot/config/stop
  grep -qF "$SELF stop" /boot/config/stop || echo "$hook" >>/boot/config/stop
  mountpoint -q /mnt/user 2>/dev/null && mkdir -p "$BB" 2>/dev/null
  echo "  ok  Tower health: black box every 10 seconds, crash check, freeze timer ($(setting watchdog on))"
}

case "$1" in
  run) run ;;
  stop) stop ;;
  pinger) pinger ;;
  install) install ;;
  *) echo "Use: $0 run|stop|pinger|install" ;;
esac
