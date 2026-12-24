#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
if [[ ! -f build/ChatClient.class || src/ChatClient.java -nt build/ChatClient.class ]]; then
    ./build.sh
fi

exec java -cp build ChatClient "$@"
