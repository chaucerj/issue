import { execFileSync } from 'node:child_process'
import { existsSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { expect, test, type Locator, type Page } from '@playwright/test'

/**
 * 主链路 e2e（spec: app-delivery）：
 * inspector 登记两条 → rectifier1 接收/提交 → inspector 退回 → rectifier1 再提交 →
 * inspector 通过关闭 + 时间线核验 → 列表筛选 → SQL 回溯造超期核验 → 退出 → 整改人越权被拒。
 *
 * 用例串行共享链路状态；主题带唯一后缀，可重复执行、互不影响既有数据。
 * 超期数据无法经 API 产生（后端拒绝过去时限），唯一合法手法是整条时间链回溯，
 * 见 docs/test-data-rules.md §2 —— 需要 sqlite3 与库文件（E2E_DB 覆写），缺则跳过。
 */
const SUFFIX = Date.now().toString(36)
const MAIN = `E2E-主链路-${SUFFIX}` // 走完整个状态机的一条
const OVERDUE = `E2E-超期-${SUFFIX}` // 待整改、用于回溯造超期的一条
const PAGED = `E2E-分页-${SUFFIX}` // 批量登记 12 条，验证分页
const REPO_ROOT = fileURLToPath(new URL('../../..', import.meta.url))
const DB = process.env.E2E_DB || fileURLToPath(new URL('../../../data/issueloop.db', import.meta.url))

/**
 * 回溯 SQL 执行：优先容器内 sqlite3（docker compose 部署下，宿主机直写 bind-mount 的库
 * 会与容器 JDBC 并发冲突导致 SQLITE_CORRUPT）；容器不可用（本地开发模式）回退宿主机直写。
 */
function backdate(sql: string) {
  try {
    execFileSync('docker', ['compose', 'exec', '-T', 'app', 'sqlite3', '/data/issueloop.db', sql], { cwd: REPO_ROOT })
  } catch {
    execFileSync('sqlite3', [DB, sql])
  }
}

/** 超期造数通道可用性：容器在跑，或本地库文件存在 */
function hasBackdateChannel() {
  try {
    execFileSync('docker', ['compose', 'exec', '-T', 'app', 'true'], { cwd: REPO_ROOT, stdio: 'ignore' })
    return true
  } catch {
    return existsSync(DB)
  }
}

let issueId = 0 // MAIN 的 id，在「通过关闭」后从详情 URL 捕获，供越权 API 测试用

async function login(page: Page, username: string) {
  await page.goto('/login')
  await page.getByPlaceholder('如 inspector').fill(username)
  await page.locator('.login-card input[type="password"]').fill('123456')
  await page.getByRole('button', { name: '登 录' }).click()
  await expect(page.getByRole('menuitem', { name: '问题列表' })).toBeVisible()
}

async function logout(page: Page) {
  await page.locator('.user-name').click()
  await page.locator('.el-dropdown-menu__item', { hasText: '退出登录' }).click()
  await page.locator('.el-message-box').getByRole('button', { name: '确定' }).click()
  await expect(page).toHaveURL(/\/login/)
}

/** 关键字过滤到唯一行，返回该行 locator */
async function soleRow(page: Page, title: string) {
  await page.getByPlaceholder('主题 / 描述').fill(title)
  await page.getByRole('button', { name: '查询' }).click()
  const rows = page.locator('.el-table__body tr', { hasText: title })
  await expect(rows).toHaveCount(1)
  return rows.first()
}

/** 登记问题（弹窗表单：主题/描述/严重程度/整改人甲/时限） */
async function registerIssue(page: Page, title: string, deadline: string) {
  await page.getByRole('button', { name: '登记问题' }).click()
  const dialog = page.locator('.el-dialog', { hasText: '登记问题' })
  await dialog.getByPlaceholder('问题主题').fill(title)
  await dialog.getByPlaceholder('问题详细描述').fill(`e2e 自动化：${title}`)
  await dialog.getByText('严重', { exact: true }).click()
  await dialog.locator('.el-select').click()
  await page.locator('.el-select-dropdown:visible .el-select-dropdown__item', { hasText: '整改人甲' }).click()
  const picker = dialog.getByPlaceholder('整改截止时间（精确到秒）')
  await picker.fill(deadline)
  await picker.press('Enter')
  await dialog.getByRole('button', { name: '提交登记' }).click()
  await expect(dialog).toBeHidden()
}

/** 行内动作：点按钮 → 弹窗填说明（选填）→ 确认 */
async function act(page: Page, row: Locator, button: string, confirm: string, comment?: string) {
  await row.getByRole('button', { name: button }).click()
  const dialog = page.locator('.el-dialog:visible')
  if (comment) await dialog.locator('textarea').fill(comment)
  await dialog.getByRole('button', { name: confirm, exact: true }).click()
  await expect(dialog).toBeHidden()
}

const day = (offset: number) => {
  const d = new Date(Date.now() + offset * 86400_000)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

test.describe.serial('问题闭环主链路', () => {
  // 5.6 verify 的「浏览器控制台无报错」：整条链路不允许任何未捕获 JS 异常
  const pageErrors: string[] = []
  test.beforeEach(async ({ page }) => {
    page.on('pageerror', (err) => pageErrors.push(String(err)))
  })
  test.afterAll(() => {
    expect(pageErrors, `页面 JS 报错:\n${pageErrors.join('\n')}`).toEqual([])
  })

  test('inspector 登录并登记两条问题', async ({ page }) => {
    await login(page, 'inspector')
    await registerIssue(page, MAIN, `${day(14)} 18:00:00`)
    await registerIssue(page, OVERDUE, `${day(14)} 18:00:00`)
    await expect((await soleRow(page, MAIN)).locator('.el-tag', { hasText: '待整改' })).toBeVisible()
  })

  test('rectifier1 接收并提交整改', async ({ page }) => {
    await login(page, 'rectifier1')
    const row = await soleRow(page, MAIN)
    await act(page, row, '接收', '确认接收', '已收到，安排本周处理')
    await expect(row.locator('.el-tag', { hasText: '整改中' })).toBeVisible()
    await act(page, row, '提交整改', '提交', '已完成更换，附现场照片')
    await expect(row.locator('.el-tag', { hasText: '待验证' })).toBeVisible()
  })

  test('inspector 退回（意见必填）', async ({ page }) => {
    await login(page, 'inspector')
    const row = await soleRow(page, MAIN)
    await act(page, row, '退回', '退回', '角落仍有杂物，彻底清理后再提交')
    await expect(row.locator('.el-tag', { hasText: '整改中' })).toBeVisible()
  })

  test('rectifier1 再提交', async ({ page }) => {
    await login(page, 'rectifier1')
    const row = await soleRow(page, MAIN)
    await act(page, row, '提交整改', '提交', '已彻底清理并复核')
    await expect(row.locator('.el-tag', { hasText: '待验证' })).toBeVisible()
  })

  test('inspector 验证通过关闭，时间线完整', async ({ page }) => {
    await login(page, 'inspector')
    const row = await soleRow(page, MAIN)
    await act(page, row, '通过', '通过并关闭', '现场复核合格')
    await expect(row.locator('.el-tag', { hasText: '已关闭' })).toBeVisible()

    await row.locator('a').click() // 进详情
    await expect(page).toHaveURL(/\/issues\/\d+$/)
    issueId = Number(page.url().split('/').pop())
    const timeline = page.locator('.el-timeline')
    // 退回后再提交 → 「提交整改」日志有两条，断言存在性即可
    for (const label of ['登记', '接收', '提交整改', '退回', '验证通过']) {
      await expect(timeline.getByText(label, { exact: true }).first()).toBeVisible()
    }
    await expect(timeline.getByText('提交整改', { exact: true })).toHaveCount(2) // 退回链完整
  })

  test('列表筛选：关键字唯一命中 + 状态页签', async ({ page }) => {
    await login(page, 'inspector')
    await page.getByRole('tab', { name: '已关闭' }).click()
    await page.getByPlaceholder('主题 / 描述').fill(MAIN)
    await page.getByRole('button', { name: '查询' }).click()
    await expect(page.locator('.el-table__body tr', { hasText: MAIN })).toHaveCount(1)
    await page.getByRole('tab', { name: '待接收' }).click()
    await expect(page.locator('.el-table__body tr', { hasText: MAIN })).toHaveCount(0) // 已关闭不在待接收
  })

  test('超期核验：SQL 回溯时间链造超期，筛选是/否生效', async ({ page }) => {
    test.skip(!hasBackdateChannel(), '既无 docker compose 容器也无本地库文件，跳过超期造数')
    // 回溯整条时间链（唯一合法造超期手法，docs/test-data-rules.md §2）：
    // 3 天前 09:00 登记、昨天 12:00 截止 → 超期且 deadline > create_time
    backdate(
      `UPDATE issue SET create_time='${day(-3)} 09:00:00', modify_time='${day(-3)} 09:00:00', deadline='${day(-1)} 12:00:00' WHERE title='${OVERDUE}';
       UPDATE issue_log SET create_time='${day(-3)} 09:00:00' WHERE issue_id=(SELECT id FROM issue WHERE title='${OVERDUE}') AND action=1;`,
    )

    await login(page, 'inspector')
    await expect((await soleRow(page, OVERDUE)).locator('.el-tag', { hasText: '超期' })).toBeVisible()

    const overdueSelect = page.locator('.el-form-item', { hasText: '超期' }).locator('.el-select')
    await overdueSelect.click()
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item', { hasText: '是' }).click()
    await page.getByRole('button', { name: '查询' }).click()
    await expect(page.locator('.el-table__body tr', { hasText: OVERDUE })).toHaveCount(1)

    await overdueSelect.click()
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item', { hasText: '否' }).click()
    await page.getByRole('button', { name: '查询' }).click()
    await expect(page.locator('.el-table__body tr', { hasText: OVERDUE })).toHaveCount(0)
  })

  test('分页查询：12 条数据翻页/换页大小/无重叠', async ({ page }) => {
    await login(page, 'inspector')
    // API 批量登记 12 条（走 API 而非弹窗：12 次弹窗太慢，登记链路已由 MAIN 覆盖）
    const created = await page.evaluate(
      async ({ suffix, deadline }) => {
        const h = { Authorization: `Bearer ${localStorage.getItem('token')}` }
        const opts = await (await fetch('/api/users/options?role=2', { headers: h })).json()
        const rectifier = opts.data.find((u: { username: string }) => u.username === 'rectifier1')
        let ok = 0
        for (let i = 1; i <= 12; i++) {
          const f = new FormData()
          f.append('title', `${suffix}-${String(i).padStart(2, '0')}`)
          f.append('description', `e2e 分页：${suffix}`)
          f.append('severity', '2')
          f.append('assigneeId', String(rectifier.id))
          f.append('deadline', deadline)
          const r = await (await fetch('/api/issues', { method: 'POST', headers: h, body: f })).json()
          if (r.code === 0) ok++
        }
        return ok
      },
      { suffix: PAGED, deadline: `${day(14)} 18:00:00` },
    )
    expect(created).toBe(12)

    // 关键字过滤到本批 → 共 12 条，首页按默认 20 条本可放下，先切 10 条/页逼出两页
    await page.getByPlaceholder('主题 / 描述').fill(PAGED)
    await page.getByRole('button', { name: '查询' }).click()
    await expect(page.locator('.count')).toHaveText('共 12 条')

    await page.locator('.el-pagination .el-select').click()
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item', { hasText: '10条/页' }).click()
    const ids = async () =>
      (await page.locator('.el-table__body tr td:first-child').allInnerTexts()).map((t) => t.trim())
    // 翻页/换页后 load() 异步刷新，轮询等行数稳定再断言
    const rowsBecome = async (n: number) => {
      await expect.poll(ids, { timeout: 5000 }).toHaveLength(n)
      return ids()
    }

    const page1 = await rowsBecome(10)

    await page.locator('.el-pager li', { hasText: '2' }).click()
    const page2 = await rowsBecome(2)
    expect(new Set([...page1, ...page2]).size).toBe(12) // 两页并集恰为 12，无重叠无遗漏

    // 换回 50 条/页 → 一页放下全部，且页码归 1
    await page.locator('.el-pagination .el-select').click()
    await page.locator('.el-select-dropdown:visible .el-select-dropdown__item', { hasText: '50条/页' }).click()
    await rowsBecome(12)
  })

  test('inspector 退出登录', async ({ page }) => {
    await login(page, 'inspector')
    await logout(page)
    await page.goto('/')
    await expect(page).toHaveURL(/\/login/) // token 已失效，深链被守卫弹回登录
  })

  test('整改人越权操作被拒（UI 无按钮 + API 403）', async ({ page }) => {
    await login(page, 'rectifier1')
    const row = await soleRow(page, OVERDUE)
    await expect(row.getByRole('button', { name: '接收' })).toBeVisible() // 本人被指派：可见接收
    await expect(row.getByRole('button', { name: '关单' })).toHaveCount(0) // 检查人专属：不渲染
    await expect(row.getByRole('button', { name: '通过' })).toHaveCount(0)

    // API 层：整改人调 inspector 专属动作 → 403 / 20002（角色拦截先于业务校验）
    const res = await page.evaluate(async (id) => {
      const r = await fetch(`/api/issues/${id}/approve`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${localStorage.getItem('token')}`, 'Content-Type': 'application/json' },
        body: '{}',
      })
      return { status: r.status, code: (await r.json()).code }
    }, issueId)
    expect(res).toEqual({ status: 403, code: 20002 })
  })
})
