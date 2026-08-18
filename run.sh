#!/usr/bin/env bash
# 一键运行：环境检查 → 端口检查 → 构建 → 启动 → 健康等待 → 信息打印
# 用法: ./run.sh          （每次构建，未变化的层命中 Docker 缓存，秒级完成）
#       ./run.sh --force  （--no-cache 强制重建镜像）
set -euo pipefail
cd "$(dirname "$0")"

die() { echo "❌ $1" >&2; exit 1; }
FORCE="${1:-}"

echo "== 1/4 环境检查 =="
docker info > /dev/null 2>&1 || die "Docker 未安装或未启动，请先启动 Docker Desktop"
docker compose version > /dev/null 2>&1 || die "缺少 docker compose v2 插件"
echo "Docker 与 Compose 可用"

echo "== 2/4 端口检查 =="
if curl -s -m 2 -o /dev/null http://localhost:8080 2>/dev/null; then
  if docker ps --format '{{.Names}}' 2>/dev/null | grep -q '^issueloop$'; then
    echo "当前 8080 由本项目容器占用，将重建/重启"
  else
    PID=$(lsof -ti:8080 2>/dev/null | head -1 || true)
    die "端口 8080 被其他进程占用（PID=${PID:-未知}，可能是 IDE 启动的旧后端）。请先停止:
      lsof -ti:8080 | xargs kill"
  fi
else
  echo "8080 空闲"
fi

echo "== 3/4 构建 =="
# 无条件构建：增量判定交给 Docker 层缓存，未变化的层秒级命中
if [ "$FORCE" = "--force" ]; then
  docker compose build --no-cache
else
  docker compose build
fi

echo "== 4/4 启动 =="
docker compose up -d

echo -n "等待服务就绪"
READY=0
for i in $(seq 1 60); do
  if curl -s -m 2 http://localhost:8080/api/ping 2>/dev/null | grep -q '"code":0'; then
    READY=1; break
  fi
  echo -n "."; sleep 2
done
echo
[ "$READY" = "1" ] || die "服务未在 120 秒内就绪，查看日志: docker compose logs -f"

cat <<'EOF'

✅ 问题闭环管理系统已启动
   访问:     http://localhost:8080
   默认账号: inspector / rectifier1 / rectifier2（密码 123456）
   演示数据: ./scripts/demo-data.sh
   日志:     docker compose logs -f
   停止:     docker compose down（数据保留在 Docker 卷 issueloop-data）
   重置数据: docker compose down -v && docker compose up -d
EOF
