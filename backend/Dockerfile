# Meet Agent — Cloud Bot Engine (Option A)
# Ubuntu + Xvfb (headed Chrome — never headless) + PulseAudio virtual mic/speaker.
# NOTE: Chrome + system packages are downloaded at image build time on YOUR host,
#       not in this repo — build it on the VPS:  docker build -t meet-agent-backend ./backend
FROM node:22-bookworm-slim

ENV DEBIAN_FRONTEND=noninteractive \
    BOT_PROFILES_DIR=/data/profiles \
    DISPLAY=:99 \
    PULSE_SINK=virtual_speaker \
    PULSE_SOURCE=virtual_mic

# Xvfb + PulseAudio + Chrome + stealth helpers
RUN apt-get update && apt-get install -y --no-install-recommends \
      xvfb pulseaudio pulseaudio-utils xauth xdotool \
      wget gnupg ca-certificates fonts-liberation \
      libasound2 libatk-bridge2.0-0 libatk1.0-0 libcups2 libdrm2 \
      libgbm1 libgtk-3-0 libnss3 libxcomposite1 libxdamage1 libxrandr2 libxss1 \
    && wget -q -O /tmp/google-chrome.deb https://dl.google.com/linux/direct/google-chrome-stable_current_amd64.deb \
    && apt-get install -y /tmp/google-chrome.deb \
    && rm /tmp/google-chrome.deb \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY package.json package-lock.json* ./
RUN npm ci --omit=dev || npm install --omit=dev
COPY tsconfig.json ./
COPY src ./src
RUN npm install --no-save typescript@^5.9 && npm run build && npm cache clean --force

COPY entrypoint.sh /usr/local/bin/entrypoint.sh
RUN chmod +x /usr/local/bin/entrypoint.sh && mkdir -p /data/profiles

VOLUME ["/data/profiles"]
EXPOSE 8787

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
