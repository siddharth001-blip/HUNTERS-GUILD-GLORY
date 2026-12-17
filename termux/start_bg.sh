#!/data/data/com.termux/files/usr/bin/bash
set -e
cd "$(dirname "$0")"

if command -v termux-wake-lock >/dev/null 2>&1; then
    termux-wake-lock || true
fi

if [ -f "accounts.json" ] && [ "${1:-}" = "--bg" ]; then
    nohup python main.py --autoload > glory.log 2>&1 &
    echo "Hunter Guild Glory Bot started in background (PID: $!)."
    echo "Live logs dekhne ke liye: tail -f glory.log"
    echo "Band karne ke liye: bash stop_bg.sh"
else
    python main.py
fi
