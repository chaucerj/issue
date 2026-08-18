#!/usr/bin/env bash
# 一键构建：环境检查 → 构建 Docker 镜像（前端 + 后端 + 运行层三阶段）
# 用法: ./build.sh
set -euo pipefail
cd "$(dirname "$0")"

die() { echo "❌ $1" >&2; exit 1; }

echo "== 环境检查 =="
docker info > /dev/null 2>&1 || die "Docker 未安装或未启动，请先启动 Docker Desktop"
docker compose version > /dev/null 2>&1 || die "缺少 docker compose v2 插件"
echo "Docker 与 Compose 可用"

echo "== 构建镜像 issueloop:latest（首次构建需下载依赖，约数分钟） =="
docker compose build
touch .docker-build-stamp
echo "✅ 构建完成"
