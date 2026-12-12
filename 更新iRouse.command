#!/bin/zsh
# © 2026 王子涵
cd -- "${0:A:h}" || exit 1
exec /usr/bin/python3 tools/update.py "$@"
