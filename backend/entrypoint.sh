#!/bin/sh
# Meet Agent — container entrypoint: virtual display + virtual audio, then the API.
set -e

echo "[entrypoint] starting Xvfb on :99"
Xvfb :99 -screen 0 1280x800x24 -ac +extension RANDR &
XVFB_PID=$!
sleep 1.5

echo "[entrypoint] starting PulseAudio with virtual speaker/mic"
pulseaudio --start --exit-idle-time=-1 --daemonize=false &
PA_PID=$!
sleep 1.5

# Virtual speaker (bot hears the meeting) + virtual mic (bot speaks into the meeting).
pactl load-module module-null-sink sink_name=virtual_speaker sink_properties=device.description=VirtualSpeaker || true
pactl load-module module-virtual-source source_name=virtual_mic source_properties=device.description=VirtualMic || true
pactl set-default-sink virtual_speaker || true
pactl set-default-source virtual_mic || true

echo "[entrypoint] starting Meet Agent API on 0.0.0.0:${PORT:-8787}"
DISPLAY=:99 node dist/server.js &
APP_PID=$!

# If any of the three dies, bring the container down so Docker restarts it.
wait -n $XVFB_PID $PA_PID $APP_PID 2>/dev/null || wait $APP_PID
echo "[entrypoint] a core process exited — shutting down"
kill $XVFB_PID $PA_PID $APP_PID 2>/dev/null || true
exit 1
