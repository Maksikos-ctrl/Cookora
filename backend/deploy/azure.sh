#!/usr/bin/env bash
# Puts the backend on a small Azure server with HTTPS. Run it in Azure Cloud Shell (Bash).
# Run it again to update the code: the server, its address, keys and data stay.
set -euo pipefail

NAME=cookora
SIZES=(Standard_B2ats_v2 Standard_B1s) # Both are free for 750 hours a month in Azure for Students.
REGIONS=(germanywestcentral polandcentral austriaeast swedencentral francecentral italynorth westeurope northeurope
  switzerlandnorth spaincentral norwayeast uksouth)
REPO=$(cd "$(dirname "$0")/../.." && pwd)
KEY=$HOME/.ssh/cookora

random_hex() { od -An -v -N "$1" -tx1 /dev/urandom | tr -d ' \n'; }

# A student subscription may use only a few regions, and they differ from person to person.
regions() {
  local allowed region
  allowed=$(az policy assignment list --disable-scope-strict-match \
    --query "[].parameters.listOfAllowedLocations.value[]" -o tsv)
  for region in "${REGIONS[@]}"; do
    if [ -z "$allowed" ] || grep -qx "$region" <<< "$allowed"; then echo "$region"; fi
  done
  # Regions outside Europe come last.
  grep -vxF "$(printf '%s\n' "${REGIONS[@]}")" <<< "$allowed" || true
}

create_server() {
  local region size available
  for region in $(regions); do
    available=$(az vm list-skus -l "$region" --resource-type virtualMachines --query "[].name" -o tsv < /dev/null) || continue
    for size in "${SIZES[@]}"; do
      grep -qx "$size" <<< "$available" || continue
      echo "Trying $size in $region..."
      az group create -n "$NAME" -l "$region" -o none
      # A 64 GB Premium disk is the one that the free offer covers.
      if az vm create -g "$NAME" -n "$NAME" -l "$region" --size "$size" --image Ubuntu2404 \
        --admin-username "$NAME" --ssh-key-values "$KEY.pub" --storage-sku Premium_LRS --os-disk-size-gb 64 \
        --public-ip-address "$NAME-ip" --public-ip-sku Standard --public-ip-address-allocation static -o none; then
        return
      fi
      echo "No luck there, cleaning up..."
      az group delete -n "$NAME" --yes
    done
  done
  echo "Azure offers no free server in the regions of this subscription. Try again later." >&2
  return 1
}

mkdir -p "$HOME/.ssh"
created=
[ -f "$KEY" ] || ssh-keygen -q -t ed25519 -N '' -f "$KEY"

if [ -z "$(az vm list --query "[?name=='$NAME'].id" -o tsv)" ]; then
  if [ "$(az group exists -n "$NAME")" = true ]; then
    echo "The resource group $NAME exists but has no server. Delete it in the Azure portal and run this again." >&2
    exit 1
  fi
  read -rp "Create a server in the subscription \"$(az account show --query name -o tsv)\"? [y/N] " answer
  [[ $answer == [yY]* ]] || exit 1
  for provider in Microsoft.Compute Microsoft.Network; do
    az provider register -n "$provider" --wait
  done
  create_server
  created=yes
fi
az vm open-port -g "$NAME" -n "$NAME" --port 80,443 -o none

ip=$(az vm show -d -g "$NAME" -n "$NAME" --query publicIps -o tsv)
# sslip.io resolves this name to the IP inside it, so HTTPS works without buying a domain.
address=${ip//./-}.sslip.io
# A new server can get an address that an older, deleted one had.
[ -z "$created" ] || ssh-keygen -R "$ip" > /dev/null 2>&1 || true

server() {
  ssh -i "$KEY" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=5 -o ServerAliveInterval=30 "$NAME@$ip" "$@"
}
echo "Connecting to the server..."
if ! server true < /dev/null 2> /dev/null; then
  # Cloud Shell can forget its files between visits, so give the server the current key.
  az vm user update -g "$NAME" -n "$NAME" -u "$NAME" --ssh-key-value "$KEY.pub" -o none
fi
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
