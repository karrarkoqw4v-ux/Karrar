#!/bin/bash
cd "$(dirname "$0")"
while true; do
  CA_BUNDLE=/root/.ccr/ca-bundle.crt PROXY=$HTTPS_PROXY /tmp/claude-0/venv/bin/python bot.py
  sleep 3
done
