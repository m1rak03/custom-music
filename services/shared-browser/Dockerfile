# Deployment template, Linux runtime validation is required before production.
FROM debian:trixie-slim
ARG SELKIES_VERSION=2.1.0
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl python3 chromium chromium-sandbox openbox xvfb xauth pulseaudio nginx-light tini && rm -rf /var/lib/apt/lists/*
RUN set -eu; cd /tmp; pkg="selkies-${SELKIES_VERSION}-debiantrixie-$(dpkg --print-architecture).deb"; curl -fsSLO "https://github.com/selkies-project/selkies/releases/download/${SELKIES_VERSION}/${pkg}"; curl -fsSLO "https://github.com/selkies-project/selkies/releases/download/${SELKIES_VERSION}/SHA256SUMS"; sha256sum --check --ignore-missing SHA256SUMS; apt-get update; apt-get install -y "./${pkg}"; rm -f "${pkg}" SHA256SUMS; rm -rf /var/lib/apt/lists/*
RUN groupadd -g 1002 capture && useradd -u 1000 -g 1002 -M guest && useradd -u 1001 -g 1002 -M capture && mkdir -p /opt/custommusic /etc/chromium/policies/managed
COPY supervisor.py cell.py front.conf /opt/custommusic/
# Policies complement the OS firewall; none of these disables Chromium's sandbox or TLS.
COPY chromium-policy.json /etc/chromium/policies/managed/custommusic.json
ENV SELKIES_ENABLE_BASIC_AUTH=false SELKIES_ADDR=127.0.0.1 SELKIES_ENABLE_HTTPS=false SELKIES_MODE=websockets SELKIES_ENABLE_DUAL_MODE=false SELKIES_ENCODER=h264enc SELKIES_FRAMERATE=24-24 SELKIES_VIDEO_BITRATE=4000-4000 SELKIES_RATE_CONTROL_MODE=cbr SELKIES_MANUAL_WIDTH=1280 SELKIES_MANUAL_HEIGHT=720 SELKIES_ENABLE_RESIZE=false SELKIES_UI_SHOW_SIDEBAR=false SELKIES_ENABLE_CLIPBOARD=false SELKIES_COMMAND_ENABLED=false SELKIES_FILE_TRANSFERS=none SELKIES_PRINTING_ENABLED=false SELKIES_MICROPHONE_ENABLED=false SELKIES_WEBCAM_ENABLED=false SELKIES_GAMEPAD_ENABLED=false SELKIES_ENABLE_SHARED=true SELKIES_ENABLE_COLLAB=true SELKIES_ENABLE_PLAYER2=false SELKIES_ENABLE_PLAYER3=false SELKIES_ENABLE_PLAYER4=false SELKIES_AUDIO_DEVICE_NAME=output.monitor
ENTRYPOINT ["/usr/bin/tini","--","python3","/opt/custommusic/cell.py"]
