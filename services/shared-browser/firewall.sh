#!/bin/sh
# Review on a dedicated Linux Docker host; run as root. Changes only named chains.
# Docker's internal:true alone does NOT prevent access to the host bridge gateway.
set -eu
[ "$(id -u)" = 0 ] || { echo 'Run on the isolated Docker host as root'; exit 1; }
iptables -N CMUSIC_EGRESS 2>/dev/null || true
iptables -F CMUSIC_EGRESS
iptables -A CMUSIC_EGRESS -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
iptables -A CMUSIC_EGRESS -s 172.30.11.10 -d 172.30.11.20 -p tcp --dport 8888 -j ACCEPT
iptables -A CMUSIC_EGRESS -s 172.30.12.10 -d 172.30.12.20 -p tcp --dport 8888 -j ACCEPT
iptables -A CMUSIC_EGRESS -s 172.30.11.10 -j REJECT
iptables -A CMUSIC_EGRESS -s 172.30.12.10 -j REJECT
iptables -A CMUSIC_EGRESS -j RETURN
iptables -C DOCKER-USER -j CMUSIC_EGRESS 2>/dev/null || iptables -I DOCKER-USER 1 -j CMUSIC_EGRESS
iptables -C INPUT -j CMUSIC_EGRESS 2>/dev/null || iptables -I INPUT 1 -j CMUSIC_EGRESS
# IPv6 is disabled on both cell networks. Host bridge filtering must be enabled.
[ "$(cat /proc/sys/net/bridge/bridge-nf-call-iptables)" = 1 ] || { echo 'Enable bridge-nf-call-iptables before starting cells'; exit 1; }
umask 077
printf 'Firewall provisioned; validate direct egress and private-address denial before use.\n' > isolation.ready
chown root:root isolation.ready
chmod 0444 isolation.ready
