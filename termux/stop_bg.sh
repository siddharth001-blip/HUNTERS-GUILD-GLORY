#!/data/data/com.termux/files/usr/bin/bash
pkill -f "python main.py" || true
if command -v termux-wake-unlock >/dev/null 2>&1; then
    termux-wake-unlock || true
fi
echo "Hunter Guild Glory Bot stopped."
