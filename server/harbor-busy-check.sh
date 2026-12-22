#!/bin/bash
# Why is Harbor busy? A look-only check for Tower. It changes nothing, restarts nothing and takes about a minute.
#
# Run it in Unraid's Terminal (the >_ icon, top right of Unraid's web page), then copy everything it prints to Claude.
# It never prints a password or a key: Harbor's key for Glowfin is only used to ask Harbor (on Tower) what it is doing.
set -u
NAME=harbor
P="$(docker inspect -f '{{.State.Pid}}' "$NAME" 2>/dev/null)"
if [ -z "$P" ] || [ "$P" = 0 ]; then echo "Harbor is not running, so there is nothing to look at."; exit 0; fi
CONFIG="$(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/config"}}{{.Source}}{{end}}{{end}}' "$NAME")"
PORT="$(docker port "$NAME" 6262/tcp 2>/dev/null | sed -n 's/.*:\([0-9][0-9]*\)$/\1/p' | head -n1)"
HZ="$(getconf CLK_TCK 2>/dev/null || echo 100)"

echo
echo "== Harbor =="
docker inspect -f '  Started {{.State.StartedAt}}, restarts {{.RestartCount}}, memory cap {{.HostConfig.Memory}}' "$NAME"
docker stats --no-stream --format '  Now: processor {{.CPUPerc}}, memory {{.MemUsage}}, disk {{.BlockIO}}, network {{.NetIO}}' "$NAME"
grep -E '^(VmRSS|VmHWM|Threads)' "/proc/$P/status" | tr -s '\t ' ' ' | tr '\n' ',' | sed 's/^/  /; s/,$/\n/'
echo "  Files: $(cd "$CONFIG" 2>/dev/null && ls -s --block-size=M -- *.db *.db-wal 2>/dev/null | tr -s ' ' | tr '\n' ',')"

jobs_now() { # what Harbor says it is doing (one small question to Harbor itself)
  [ -r "$CONFIG/glowfin-key" ] && [ -n "$PORT" ] || return 0
  printf 'header = "X-Api-Key: %s"\n' "$(tr -d '\r\n' <"$CONFIG/glowfin-key")" |
    curl -fsS -m 10 -K - "http://127.0.0.1:$PORT/api/v1/jobs/active" 2>/dev/null |
    grep -oE '"(kind|state)":"[a-z_]+"' | sort | uniq -c | sort -rn | head -n 12 | sed 's/^/  /'
}
echo
echo "== Jobs at the start =="
jobs_now

cpu() { awk '{sub(/^.*\) /, ""); print $12 + $13}' "/proc/$P/stat"; }
io() { awk -v k="$1:" '$1 == k {print $2}' "/proc/$P/io"; }
net() { awk -F'[: ]+' '/eth0/ {print $'"$1"'}' "/proc/$P/net/dev"; }
threads() { cat /proc/"$P"/task/*/stat 2>/dev/null | awk '{id = $1; sub(/^.*\) /, ""); print id, $12 + $13}'; }

echo
echo "== Six looks, 10 seconds each =="
for _ in 1 2 3 4 5 6; do
  c="$(cpu)"; r="$(io read_bytes)"; w="$(io write_bytes)"; rc="$(io rchar)"; sc="$(io syscr)"; ni="$(net 3)"; no="$(net 11)"; t="$(threads)"
  sleep 10
  busy="$({ echo "$t"; echo --; threads; } | awk -v hz="$HZ" '/^--/ {b = 1; next} !b {a[$1] = $2; next} {d = ($2 - a[$1]) * 100 / hz / 10; if (d >= 3) printf "%d ", d}' | tr ' ' '\n' | sort -rn | head -n 8 | tr '\n' ' ')"
  echo "  $(date +%T) processor $(( ($(cpu) - c) * 10 / (HZ / 100) / 100 ))%, disk read $(( ($(io read_bytes) - r) / 1024 )) KB, disk written $(( ($(io write_bytes) - w) / 1024 )) KB, all reads $(( ($(io rchar) - rc) / 1024 )) KB in $(( $(io syscr) - sc )) goes, network in $(( ($(net 3) - ni) / 1024 )) KB, out $(( ($(net 11) - no) / 1024 )) KB, busy threads: $busy"
done

echo
echo "== Jobs at the end =="
jobs_now

read -r -d '' PY <<'PYEOF'
import collections, json, re, sys, time
part, parts = None, collections.defaultdict(list)
for line in sys.stdin.buffer.read().decode("utf-8", "replace").split("\n"):
    if line.startswith("@@@"):
        part = line[3:]
    else:
        parts[part].append(line)
names = dict(l.rsplit(" ", 1)[::-1] for l in parts["names"] if " " in l)
def ip(h):
    if len(h) == 8:
        return ".".join(str(b) for b in bytes.fromhex(h)[::-1])
    b = b"".join(bytes.fromhex(h[i:i + 8])[::-1] for i in range(0, 32, 8))
    return ".".join(map(str, b[12:])) if b[:10] == b"\0" * 10 else "an IPv6 address"
into, out = collections.Counter(), collections.Counter()
for l in parts["net"]:
    f = l.split()
    if len(f) < 4 or ":" not in f[1] or f[3] != "01":
        continue
    lport, (rip, rport) = int(f[1].split(":")[1], 16), f[2].split(":")
    who = ip(rip)
    local = re.match(r"(10\.|127\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)", who)
    who = names.get(who) or (who if local else "the internet")
    if lport == 6262:
        into[who] += 1
    else:
        out[who + (":" + str(int(rport, 16)) if local or who in names.values() else "")] += 1
print("\n== Open connections ==")
print("  To Harbor: " + (", ".join(f"{k} x{v}" for k, v in into.most_common(12)) or "none"))
print("  From Harbor: " + (", ".join(f"{k} x{v}" for k, v in out.most_common(12)) or "none"))
try:
    series = json.loads("\n".join(parts["counts"]))["series"]
except Exception as e:
    print("\nCould not read Harbor's own counts:", e)
    series = {}
now = int(time.time()) // 3600
for title, back in (("this hour and the one before", 1), ("last 24 hours", 23)):
    rows = collections.defaultdict(list)
    for key, v in series.items():
        s = collections.Counter()
        for h, c in (v.get("h") or {}).items():
            if int(h) >= now - back:
                for k, n in c.items():
                    s[k] = max(s[k], n) if k in ("maxms", "limitms") else s[k] + n
        if s:
            rows[v.get("g")].append((v, key, s))
    print(f"\n== Harbor's own counts, {title} ==")
    for v, _, s in sorted(rows["job"], key=lambda r: -r[2]["summs"])[:14]:
        print(f"  job {v['k']}: {s['runs']} runs, {s['summs'] / 1000:.0f} s in all, longest {s['maxms'] / 1000:.0f} s, failed {s['failed']}")
    for v, _, s in sorted(rows["check"], key=lambda r: -r[2]["maxms"])[:8]:
        print(f"  check {v['k']}: {s['runs']} runs, longest {s['maxms'] / 1000:.1f} s, over its limit {s['over']}")
    for v, key, s in sorted(rows["page"], key=lambda r: -r[2]["asks"])[:8]:
        print(f"  page {key[5:]}: opened {s['opens']}, asked {s['asks']} times, loops {s['loops']}, freezes {s['freezes']}")
    for v, _, s in sorted(rows["site"], key=lambda r: -r[2]["tries"])[:8]:
        print(f"  site {v['n']}: {s['tries']} calls, {s['worked']} worked")
    for v, _, s in sorted(rows["log"], key=lambda r: -r[2]["n"])[:8]:
        print(f"  log x{s['n']}: {(v.get('s') or '')[:180]}")
def plain(l):
    l = re.sub(r"^\S*\d{4}[/-]\d\d[/-]\d\d[T ][\d:.]+Z? ", "", l)
    return re.sub(r"\d+", "#", re.sub(r'"[^"]*"', '"..."', re.sub(r"https?://\S+", "(address)", l)))[:150]
logs = [l for l in parts["logs"] if l.strip()]
print(f"\n== Harbor's log, last 3 hours: {len(logs)} lines, the most repeated ==")
for l, n in collections.Counter(map(plain, logs)).most_common(14):
    print(f"  x{n} {l}")
print("  Slow things it wrote down:")
for l in [l for l in logs if re.search(r"\b(took|built in) [\dhms.]*(\d{2,}(\.\d+)?s|\dm)", l)][-10:]:
    print("  " + re.sub(r"https?://\S+", "(address)", l)[:180])
PYEOF

{
  echo "@@@names"
  for c in $(docker ps -q); do docker inspect -f '{{$n := .Name}}{{range .NetworkSettings.Networks}}{{if .IPAddress}}{{$n}} {{.IPAddress}}{{"\n"}}{{end}}{{end}}' "$c"; done | sed 's#^/##' | grep .
  echo "@@@net"
  cat "/proc/$P/net/tcp" "/proc/$P/net/tcp6" 2>/dev/null
  echo "@@@counts"
  cat "$CONFIG/harbor-issues.json" 2>/dev/null
  echo
  echo "@@@logs"
  docker logs --since 3h "$NAME" 2>&1 | tail -n 20000
} | docker exec -i benflix-games python3 -c "$PY"

echo
echo "Done. Nothing was changed. Copy everything above and send it to Claude."
