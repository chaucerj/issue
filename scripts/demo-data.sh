#!/usr/bin/env bash
# 生成覆盖状态机各节点的演示数据（通过真实 API 驱动，可重复执行）
# 用法: ./scripts/demo-data.sh [API_BASE=	http://localhost:8080] [SQLITE_DB=./server/data/issueloop.db]
#   SQLITE_DB 仅用于把最后一条的截止日期改到昨天（API 禁止登记过去日期），需本机有 sqlite3
set -euo pipefail
BASE="${1:-http://localhost:8080}"
DB="${2:-./server/data/issueloop.db}"

jget() { python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)"; }

login() {
  curl -sf -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
    -d "{\"username\":\"$1\",\"password\":\"$2\"}" | jget "['data']['token']"
}

TI=$(login inspector 123456)
T1=$(login rectifier1 123456)
DAY7=$(date -v+7d +%F 2>/dev/null || date -d "+7 day" +%F)   # macOS / GNU date 兼容
TODAY=$(date +%F)

reg() { # reg <主题> <严重程度> -> issueId
  curl -sf -X POST "$BASE/api/issues" -H "Authorization: Bearer $TI" -H 'Content-Type: application/json' \
    -d "{\"title\":\"$1\",\"description\":\"演示数据：$1\",\"severity\":$2,\"assigneeId\":$ASSIGNEE_ID,\"deadline\":\"$DAY7\"}" \
    | jget "['data']['id']"
}
act() { # act <token> <id> <verb> [comment]
  local body='{}'
  [ -n "${4:-}" ] && body=$(printf '{"comment":"%s"}' "$4")
  curl -sf -X POST "$BASE/api/issues/$2/$3" -H "Authorization: Bearer $1" -H 'Content-Type: application/json' -d "$body" > /dev/null
}

ASSIGNEE_ID=$(curl -sf "$BASE/api/users/options?role=2" -H "Authorization: Bearer $TI" | jget "['data'][0]['id']")
echo "整改人 id = ${ASSIGNEE_ID}，生成下列问题："

ID_A=$(reg "A-待整改：灭火器过期未更换" 1)
echo "A 待整改      id=$ID_A"

ID_B=$(reg "B-整改中：配电箱线路裸露" 2); act "$T1" "$ID_B" accept "已领取，准备材料"
echo "B 整改中      id=$ID_B"

ID_C=$(reg "C-待验证：应急照明灯故障" 2); act "$T1" "$ID_C" accept; act "$T1" "$ID_C" submit "已更换灯管并测试正常"
echo "C 待验证      id=$ID_C"

ID_D=$(reg "D-已关闭：安全标识褪色" 1)
act "$T1" "$ID_D" accept; act "$T1" "$ID_D" submit "已重新张贴标识"; act "$TI" "$ID_D" approve "整改到位"
echo "D 已关闭      id=$ID_D"

ID_E=$(reg "E-退回后再整改：通道划线磨损" 2)
act "$T1" "$ID_E" accept; act "$T1" "$ID_E" submit "已补划"
act "$TI" "$ID_E" reject "划线颜色不符合规范，请按黄色重划后提交"
act "$T1" "$ID_E" submit "已按黄色规范重划完成"
echo "E 退回后再整改(当前=待验证) id=$ID_E"

ID_F=$(reg "F-将造为超期：护栏螺栓松动" 3)
act "$T1" "$ID_F" accept
if command -v sqlite3 > /dev/null && [ -f "$DB" ]; then
  YESTERDAY=$(date -v-1d +%F 2>/dev/null || date -d "-1 day" +%F)
  sqlite3 "$DB" "UPDATE issue SET deadline='$YESTERDAY' WHERE id=$ID_F;"
  echo "F 超期(整改中) id=$ID_F  (deadline 已置为 $YESTERDAY)"
else
  echo "F 未超期(整改中) id=$ID_F  (未找到 $DB 或无 sqlite3，明天起自动超期)"
fi

cat <<'EOF'

手动测试建议（UI: inspector / rectifier1 / rectifier2，密码 123456）：
 1. rectifier1 在列表对 A 点「接收」→ 整改中；再「提交整改」→ 待验证
 2. inspector 对 C 点「通过」→ 已关闭；对 E 点「退回」不填意见 → 应被拦截(意见必填)，填意见 → 退回整改中
 3. rectifier2 登录：A/B 无「接收/提交」按钮（非被指派人）；对 C 也无「通过/退回」
 4. inspector 对 F「改时限」到未来日期 → 超期红标消失；状态与更新时间不变
 5. 负向（curl）：对已关闭的 D 再 approve → 30004；rectifier1 调 approve → 403
EOF
