#!/bin/bash
set -euo pipefail

cd "$(dirname "$0")"
mkdir -p build
javac --release 17 -encoding UTF-8 -d build src/ChatServer.java src/ChatClient.java src/ChatGames.java src/NickColor.java
