#!/usr/bin/env bash
# Puts the backend on a small AWS Lightsail server with HTTPS. Run it in AWS CloudShell.
# Run it again to update the code: the server, its address, keys and data stay.
set -euo pipefail

NAME=cookora
export AWS_DEFAULT_REGION=${COOKORA_REGION:-eu-central-1}
export AWS_REGION=$AWS_DEFAULT_REGION AWS_PAGER=""
REPO=$(cd "$(dirname "$0")/../.." && pwd)
KEY=$HOME/.ssh/cookora-$AWS_REGION.pem

lightsail() { aws lightsail "$@" --output text; }

random_hex() { od -An -v -N "$1" -tx1 /dev/urandom | tr -d ' \n'; }

state() {
  lightsail get-instances --query "instances[?name=='$NAME'].state.name"
}

static_ip() {
  lightsail get-static-ips --query "staticIps[?name=='$NAME-ip'].ipAddress"
}

if [ -z "$(state)" ]; then
  # The cheapest Linux plan with 1 GB of memory and a public IPv4 address.
  plan=$(lightsail get-bundles --query "bundles[?isActive && ramSizeInGb==\`1.0\` && publicIpv4AddressCount==\`1\` && contains(supportedPlatforms, 'LINUX_UNIX')].[price, bundleId]" | sort -n | head -n 1)
  read -r price bundle_id <<< "$plan"
  read -rp "Create a server in $AWS_REGION for \$$price a month? [y/N] " answer
  [[ $answer == [yY]* ]] || exit 1
  lightsail create-instances --instance-names "$NAME" --availability-zone "${AWS_REGION}a" \
    --blueprint-id ubuntu_24_04 --bundle-id "$bundle_id" > /dev/null
fi

echo "Waiting for the server..."
for _ in {1..60}; do
  [ "$(state)" = running ] && break
  sleep 5
done
[ "$(state)" = running ] || { echo "The server is not running. Check it in the Lightsail console." >&2; exit 1; }

[ -n "$(static_ip)" ] || lightsail allocate-static-ip --static-ip-name "$NAME-ip" > /dev/null
attached=$(lightsail get-static-ip --static-ip-name "$NAME-ip" --query staticIp.attachedTo)
[ "$attached" = "$NAME" ] ||
  lightsail attach-static-ip --static-ip-name "$NAME-ip" --instance-name "$NAME" > /dev/null
lightsail put-instance-public-ports --instance-name "$NAME" --port-infos \
  fromPort=22,toPort=22,protocol=tcp fromPort=80,toPort=80,protocol=tcp fromPort=443,toPort=443,protocol=tcp > /dev/null

ip=$(static_ip)
# sslip.io resolves this name to the IP inside it, so HTTPS works without buying a domain.
address=${ip//./-}.sslip.io

mkdir -p "$HOME/.ssh"
(umask 077 && lightsail download-default-key-pair --query privateKeyBase64 > "$KEY")
server() {
  ssh -i "$KEY" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=5 -o ServerAliveInterval=30 "ubuntu@$ip" "$@"
}
for attempt in {1..30}; do
  server true < /dev/null 2> /dev/null && break
  [ "$attempt" -lt 30 ] || { server true; exit 1; }
  sleep 5
done

echo "Installing Docker..."
server 'bash -s' << 'REMOTE'
set -euo pipefail
sudo cloud-init status --wait > /dev/null || true
if ! command -v docker > /dev/null; then
  export DEBIAN_FRONTEND=noninteractive
  sudo apt-get -qq -o DPkg::Lock::Timeout=300 update
  sudo -E apt-get -qq -o DPkg::Lock::Timeout=300 install docker.io docker-buildx docker-compose-v2 > /dev/null
fi
if [ ! -f /swapfile ]; then
  sudo fallocate -l 1G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile > /dev/null
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab > /dev/null
  sudo swapon /swapfile
fi
mkdir -p cookora
REMOTE

if ! server 'test -s cookora/.env' < /dev/null; then
  read -rsp "Gemini API key (hidden while you paste, Enter to skip): " gemini_key
  echo
  server 'umask 077 && cat > cookora/.env.new && mv cookora/.env.new cookora/.env' << ENV
COMPOSE_FILE=docker-compose.yml:docker-compose.cloud.yml
SITE_ADDRESS=$address
POSTGRES_PASSWORD=$(random_hex 24)
DEV_TOKEN=$(random_hex 32)
GEMINI_API_KEY=$gemini_key
GEMINI_MODEL=gemini-3.5-flash-lite
AI_DAILY_LIMIT=100
GOOGLE_MAPS_API_KEY=
FIREBASE_PROJECT_ID=
ENV
fi

echo "Starting Cookora..."
git -C "$REPO" archive HEAD:backend | server 'cd cookora && rm -rf app deploy && tar x'
server 'cd cookora && sudo docker compose up -d --build --remove-orphans --quiet-pull && sudo docker compose restart caddy && sudo docker image prune -f > /dev/null'

echo "Waiting for HTTPS..."
curl -fsS --retry 30 --retry-delay 5 --retry-all-errors "https://$address/health" 2> /dev/null ||
  { echo "https://$address/health does not answer. See: sudo docker compose logs" >&2; exit 1; }

cat << DONE


Ready. Put these lines into local.properties and rebuild the app. The token is a password: do not share it.

COOKORA_API_URL=https://$address
COOKORA_DEV_TOKEN=$(server 'grep ^DEV_TOKEN= cookora/.env' | cut -d= -f2-)
DONE
