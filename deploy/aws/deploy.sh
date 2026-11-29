#!/bin/bash
# Runs ON the EC2 host (invoked by GitHub Actions through SSM Run Command).
# Usage: deploy.sh <image-tag>
set -euo pipefail

APP_DIR=/opt/vanguard
TAG="${1:-latest}"
cd "$APP_DIR"

if [ ! -f .env ]; then
  echo "ERROR: $APP_DIR/.env is missing (it is created by EC2 user data at first boot)." >&2
  exit 1
fi

# Wait for first-boot provisioning (docker + compose plugin) if it is still running
for i in $(seq 1 60); do
  if docker compose version >/dev/null 2>&1; then break; fi
  echo "Waiting for Docker / Compose to be installed... ($i)"
  sleep 10
done

# Load AWS_REGION, ECR_REGISTRY, DEPLOY_BUCKET
set -a; source .env; set +a
export AWS_DEFAULT_REGION="$AWS_REGION"

# Pin the image tag in .env so restarts/reboots keep running the same release
sed -i '/^IMAGE_TAG=/d' .env
echo "IMAGE_TAG=${TAG}" >> .env

aws s3 cp "s3://${DEPLOY_BUCKET}/deploy/docker-compose.yml" "$APP_DIR/docker-compose.yml"

aws ecr get-login-password --region "$AWS_REGION" \
  | docker login --username AWS --password-stdin "$ECR_REGISTRY"

docker compose pull
docker compose up -d --remove-orphans
docker image prune -af --filter "until=72h" || true

echo "Deployed tag ${TAG}"
docker compose ps
