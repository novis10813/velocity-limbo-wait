#!/usr/bin/env bash
# End-to-end check on an isolated Docker network. Usage: test/e2e/e2e.sh [premium|offline]...
set -euo pipefail
cd "$(dirname "$0")"
export UID_GID="$(id -u):$(id -g)"
velocity_jar="${VELOCITY_JAR:-/mnt/raid1/velocity/velocity-4.4.1-1.jar}"
autostopper_jar="${AUTOSTOPPER_JAR:-/mnt/raid1/velocity/plugins/AutoStopper-3.0.1.jar}"
plugin_jar=(../../build/libs/velocity-limbo-wait-*.jar)
[ -d node_modules ] || npm install --silent --no-package-lock
[ $# -gt 0 ] || set -- premium offline
rm -rf work && mkdir work
trap 'docker compose down -t 2 >/dev/null 2>&1' EXIT

status=0
for case in "$@"; do
  docker compose down -t 2 >>work/compose.log 2>&1
  dir="work/$case"
  mkdir -p "$dir"/{limbo,backend,velocity/plugins/autostopper}
  cp limbo.toml "$dir/limbo/server.toml"
  cp backend.toml "$dir/backend/server.toml"
  cp autostopper.yml "$dir/velocity/plugins/autostopper/config.yml"
  cp "$velocity_jar" "$dir/velocity/velocity.jar"
  cp "$autostopper_jar" "$dir/velocity/plugins/"
  cp "${plugin_jar[0]}" "$dir/velocity/plugins/"
  # LibreLogin is left out: "try" stands in for where it sends the player first.
  first=lobby; command=""
  if [ "$case" = offline ]; then first=limbo; command="/server lobby"; fi
  echo -n test-only >"$dir/velocity/forwarding.secret"
  cat >"$dir/velocity/velocity.toml" <<TOML
config-version = "2.9"
bind = "0.0.0.0:25577"
online-mode = false
force-key-authentication = false
player-info-forwarding-mode = "none"
[servers]
lobby = "lobby:25565"
limbo = "limbo:25565"
try = ["$first"]
[forced-hosts]
[advanced]
read-timeout = 180000
TOML
  export WORK="./$dir"
  { docker compose up -d --build dockerproxy limbo velocity && docker compose create lobby; } >>work/compose.log 2>&1 ||
    { cat work/compose.log; exit 1; }
  for _ in $(seq 60); do
    docker compose logs velocity 2>&1 | grep -q 'Done (' && break
    sleep 1
  done
  echo "== $case"
  result=0; node client.js "lw_$case" "$command" || result=$?
  docker compose logs velocity >"$dir/velocity.log" 2>&1
  [ "$result" = 0 ] || { status=1; tail -30 "$dir/velocity.log"; }
done
exit $status
