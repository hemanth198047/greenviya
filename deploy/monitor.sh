#!/usr/bin/env bash
# Run from cron on another machine. Exits non-zero when the server is not healthy, so cron mails you.
set -euo pipefail
url="${1:?usage: monitor.sh https://your-api}"
curl -fsS --max-time 10 "$url/actuator/health" | grep -q '"status":"UP"'
