#!/bin/sh
set -eu

# A newly mounted named volume is root-owned. Initialize only the configured
# storage directory, then run the JVM with no root privileges.
storage_root="${RECONFORGE_STORAGE_ROOT:-/var/lib/reconforge/storage}"
mkdir -p "${storage_root}"
chown reconforge:reconforge "${storage_root}"

exec su-exec reconforge "$@"
