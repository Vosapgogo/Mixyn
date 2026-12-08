#!/bin/bash
# Makes macOS run scripts/backup.sh every day at 20:00. If the Mac sleeps then, it runs on waking;
# if the Mac is switched off, that day is skipped. A failed backup shows a notification.
#
# Usage:  scripts/schedule-backup.sh        turn on
#         scripts/schedule-backup.sh off    turn off
set -euo pipefail
cd "$(dirname "$0")/.."

LABEL="com.mixyn.backup"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"

launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
if [ "${1:-}" = "off" ]; then
    rm -f "$PLIST"
    echo "Daily backup is off."
    exit 0
fi

mkdir -p "$HOME/Library/LaunchAgents" "$HOME/Library/Logs"
cat > "$PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>Label</key><string>$LABEL</string>
    <key>ProgramArguments</key>
    <array>
        <string>/bin/bash</string>
        <string>-c</string>
        <string>/bin/bash "\$0" || { osascript -e 'display notification "Start Docker and run scripts/backup.sh" with title "Mixyn backup failed"'; exit 1; }</string>
        <string>$PWD/scripts/backup.sh</string>
    </array>
    <key>EnvironmentVariables</key>
    <dict>
        <key>PATH</key><string>/usr/local/bin:/opt/homebrew/bin:/usr/bin:/bin</string>
    </dict>
    <key>StartCalendarInterval</key>
    <dict>
        <key>Hour</key><integer>20</integer>
        <key>Minute</key><integer>0</integer>
    </dict>
    <key>StandardOutPath</key><string>$HOME/Library/Logs/mixyn-backup.log</string>
    <key>StandardErrorPath</key><string>$HOME/Library/Logs/mixyn-backup.log</string>
</dict>
</plist>
EOF
launchctl bootstrap "gui/$(id -u)" "$PLIST"
echo "Daily backup is on (20:00). Log: $HOME/Library/Logs/mixyn-backup.log"
