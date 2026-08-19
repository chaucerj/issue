#!/usr/bin/env bash
# 生成覆盖状态机所有状态的演示数据（通过真实 API 驱动，可重复执行）
# 用法: ./scripts/demo-data.sh [API基地址] [SQLite库文件]   （两个可选位置参数，
#   默认 http://localhost:8080 与 server/data/issueloop.db）
#   库文件参数仅本地开发模式直连用；docker 部署下库在命名卷，自动改走容器内 sqlite3
# 前置：后端需为最新代码（3.3+ 列表筛选 / 3.4 详情与关单），脚本开头会探测旧版本并提示重启。
set -euo pipefail
cd "$(dirname "$0")/.." # 锚定仓库根：docker compose 与相对 DB 路径均以此为基准
BASE="${1:-http://localhost:8080}"
DB="${2:-server/data/issueloop.db}"

jget() { python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)"; }

die() { echo "❌ $1" >&2; exit 1; }

api() { # api <method> <path> <token> [json]
  local method=$1 path=$2 token=$3 json=${4:-}
  local args=(-s -m 10 -X "$method" "$BASE$path" -H "Authorization: Bearer $token")
  if [ -n "$json" ]; then
    args+=(-H 'Content-Type: application/json' -d "$json")
  fi
  local resp code
  resp=$(curl "${args[@]}") || die "请求失败: $method $path（后端未启动？）"
  code=$(echo "$resp" | jget "['code']" 2>/dev/null || echo "parse-error")
  [ "$code" = "0" ] || die "$method $path 失败: $resp"
  echo "$resp"
}

login() {
  api POST /api/auth/login "" "{\"username\":\"$1\",\"password\":\"$2\"}" | jget "['data']['token']"
}

echo "== 后端版本预检 =="
INSPECTOR_TOKEN=$(login inspector 123456) || exit 1
RECTIFIER1_TOKEN=$(login rectifier1 123456)
RECTIFIER2_TOKEN=$(login rectifier2 123456)
# 3.4 详情接口探针：新后端返回统一信封（code=30009 问题不存在）；旧后端是 404 ProblemDetail（无 code 字段）
PROBE=$(curl -s -m 5 "$BASE/api/issues/99999999" -H "Authorization: Bearer $INSPECTOR_TOKEN")
echo "$PROBE" | grep -q '"code"' || die "后端为旧版本（缺少详情/筛选接口）。请重启后端加载最新代码后重试。"
echo "预检通过"

DAY14="$(date -v+14d +%F 2>/dev/null || date -d "+14 day" +%F) 18:00:00"
TODAY=$(date +%F)

reg() { # reg <主题> <严重程度> <整改人id> —— 登记接口为 multipart（附件功能）
  local resp code
  resp=$(curl -s -m 10 -X POST "$BASE/api/issues" -H "Authorization: Bearer $INSPECTOR_TOKEN" \
    -F "title=$1" -F "description=演示数据：$1" -F "severity=$2" -F "assigneeId=$3" -F "deadline=$DAY14")
  code=$(echo "$resp" | jget "['code']" 2>/dev/null || echo parse-error)
  [ "$code" = "0" ] || die "登记失败: $1 → $resp"
  echo "$resp" | jget "['data']['id']"
}
do_action() { # do_action <token> <id> <verb> [comment] —— 动作接口 comment 为 form 参数（附件功能的简化形态）
  local args=(-s -m 10 -X POST "$BASE/api/issues/$2/$3" -H "Authorization: Bearer $1") resp code
  [ -n "${4:-}" ] && args+=(-H 'Content-Type: application/x-www-form-urlencoded' --data-urlencode "comment=$4")
  resp=$(curl "${args[@]}")
  code=$(echo "$resp" | jget "['code']" 2>/dev/null || echo parse-error)
  [ "$code" = "0" ] || die "动作失败: $2/$3($4) → $resp"
}

R1_ID=$(api GET "/api/users/options?role=2" "$INSPECTOR_TOKEN" | jget "['data'][0]['id']")
R2_ID=$(api GET "/api/users/options?role=2" "$INSPECTOR_TOKEN" | jget "['data'][1]['id']")
echo "整改人: id=${R1_ID}(甲) id=${R2_ID}(乙)"

echo "== 生成（每个状态页签至少 2 条） =="
A1=$(reg "A1-待整改·灭火器过期" 1 "$R1_ID");                        echo "待整改   id=$A1"
A2=$(reg "A2-待整改·配电箱线路裸露" 3 "$R2_ID");                    echo "待整改   id=$A2"

B1=$(reg "B1-整改中·应急照明故障" 2 "$R1_ID"); do_action "$RECTIFIER1_TOKEN" "$B1" accept "已领取";  echo "整改中   id=$B1"
B2=$(reg "B2-整改中·护栏螺栓松动(超期)" 3 "$R1_ID"); do_action "$RECTIFIER1_TOKEN" "$B2" accept;    echo "整改中   id=$B2 (将置为超期)"

C1=$(reg "C1-待验证·安全标识褪色" 1 "$R2_ID")
do_action "$RECTIFIER2_TOKEN" "$C1" accept; do_action "$RECTIFIER2_TOKEN" "$C1" submit "已重新张贴标识";                 echo "待验证   id=$C1"
C2=$(reg "C2-退回后再提交·通道划线磨损" 2 "$R1_ID")
do_action "$RECTIFIER1_TOKEN" "$C2" accept; do_action "$RECTIFIER1_TOKEN" "$C2" submit "已补划"
do_action "$INSPECTOR_TOKEN" "$C2" reject "颜色不符合规范，请按黄色重划"; do_action "$RECTIFIER1_TOKEN" "$C2" submit "已按黄色规范重划"; echo "待验证   id=$C2 (含退回历史)"

E1=$(reg "E1-退回待改·货架超载堆放" 2 "$R2_ID")
do_action "$RECTIFIER2_TOKEN" "$E1" accept; do_action "$RECTIFIER2_TOKEN" "$E1" submit "已清理"
do_action "$INSPECTOR_TOKEN" "$E1" reject "角落仍有杂物，彻底清理后再提交";                        echo "整改中   id=$E1 (退回后待再整改)"

D1=$(reg "D1-已关闭·消防栓门损坏" 2 "$R1_ID")
do_action "$RECTIFIER1_TOKEN" "$D1" accept; do_action "$RECTIFIER1_TOKEN" "$D1" submit "已更换门锁"; do_action "$INSPECTOR_TOKEN" "$D1" approve "整改到位"; echo "已关闭   id=${D1} (验证通过关闭)"
D2=$(reg "D2-直接关单·重复登记" 1 "$R1_ID"); do_action "$INSPECTOR_TOKEN" "$D2" close "与既有问题重复，直接关单";  echo "已关闭   id=$D2 (检查人直接关单)"

# 造超期数据：必须回溯整条时间链（规则见 docs/test-data-rules.md）
# 通道：docker 部署库在命名卷 → 容器内 sqlite3；本地开发回退宿主机直连 $DB
IN_CONTAINER=0
docker compose exec -T app true > /dev/null 2>&1 && IN_CONTAINER=1
sqlex() {
  if [ "$IN_CONTAINER" = 1 ]; then docker compose exec -T app sqlite3 /data/issueloop.db "$1"
  else sqlite3 "$DB" "$1"; fi
}
if [ "$IN_CONTAINER" = 1 ] || { command -v sqlite3 > /dev/null && [ -f "$DB" ]; }; then
  YESTERDAY=$(date -v-1d +%F 2>/dev/null || date -d "-1 day" +%F)
  D3AGO=$(date -v-3d +%F 2>/dev/null || date -d "-3 day" +%F)
  # 不变量 deadline > create_time：3 天前创建登记/接收、昨天截止 → 已超期 1 天且时间线自洽
  sqlex "UPDATE issue SET create_time='$D3AGO 09:00:00', modify_time='$D3AGO 10:30:00', deadline='$YESTERDAY 12:00:00' WHERE id=$B2;
         UPDATE issue_log SET create_time='$D3AGO 09:00:00' WHERE issue_id=$B2 AND action=1;
         UPDATE issue_log SET create_time='$D3AGO 10:30:00' WHERE issue_id=$B2 AND action=2;"
  echo "B2 已回溯为：${D3AGO} 09:00 创建 → ${YESTERDAY} 12:00 截止（超期约 1 天，时间线自洽）"
  # 自检：不允许 deadline <= create_time 的脏数据
  DIRTY=$(sqlex "SELECT COUNT(*) FROM issue WHERE deadline <= create_time;")
  [ "$DIRTY" = "0" ] || die "生成数据含脏数据（deadline<=create_time）${DIRTY} 条，检查造数规则"
  echo "自检通过：无 截止时间<=创建时间 的数据"
else
  echo "提示：容器未运行且未找到 $DB / sqlite3，跳过超期造数与自检（规则见 docs/test-data-rules.md）"
fi

echo
echo "== 完成。页签预期：待整改=$A1,$A2 · 整改中=$B1,$B2(超期),$E1 · 待验证=$C1,$C2 · 已关闭=$D1,$D2 =="
cat <<'EOF'

手动测试建议（inspector / rectifier1 / rectifier2，密码 123456）：
 1. 页签切换：待接收应只显示 A1/A2；整改中含 B2 超期红标；已关闭含 D1/D2
 2. rectifier1 登录：仅 A1/B1/B2/C2/D 系列可见操作按钮（A2/C1/E1 归 rectifier2）
 3. 详情页：C2 时间线可见完整退回链（登记→接收→提交→退回→再提交）；D2 可见"关单"记录
 4. 负向：对 D1 再通过 → 30004；rectifier1 调通过 → 403；退回 C1 不填意见 → 30006
EOF
