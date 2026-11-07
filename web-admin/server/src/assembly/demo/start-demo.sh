#!/bin/sh
set -eu

SCRIPT_DIR=$(CDPATH= cd "$(dirname "$0")" && pwd)
cd "$SCRIPT_DIR"

if ! command -v java >/dev/null 2>&1; then
    printf '%s\n' 'Java wurde nicht gefunden. Installieren Sie JDK 17 oder neuer.' >&2
    exit 1
fi

exec java -cp 'web-admin-server.jar:lib/*' de.oopexpert.security.webadmin.WebAdminServer "$@"
