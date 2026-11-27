#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
build_root="$(mktemp -d /tmp/pet-ads-build.XXXXXX)"
trap 'rm -rf "$build_root"' EXIT

for service in api catalog favorites; do
  cp -R "$repo_root/$service" "$build_root/$service"
done

cat > "$build_root/compose-build.yml" <<EOF
services:
  animals-api:
    build:
      context: $build_root/api
      dockerfile: Dockerfile
  catalog-api:
    build:
      context: $build_root/catalog
      dockerfile: Dockerfile
  favorites-api:
    build:
      context: $build_root/favorites
      dockerfile: Dockerfile
EOF

compose_files=(-f "$repo_root/docker-compose.yml" -f "$build_root/compose-build.yml")
docker compose "${compose_files[@]}" build --print \
  | docker buildx bake \
      --allow="fs.read=$build_root/api" \
      --allow="fs.read=$build_root/catalog" \
      --allow="fs.read=$build_root/favorites" \
      -f -

docker compose -f "$repo_root/docker-compose.yml" up -d
docker compose -f "$repo_root/docker-compose.yml" ps
