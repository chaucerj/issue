import { defineConfig } from '@playwright/test'

// e2e 面向「已运行的完整系统」（默认 docker compose 起在 8080），不自行拉起服务。
// 前置：应用运行中；超期造数需要宿主机 sqlite3 与库文件（E2E_DB 可覆写，缺则跳过该用例）。
export default defineConfig({
  testDir: './tests/e2e',
  timeout: 30_000,
  workers: 1, // 用例共享业务链路状态，必须串行
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://localhost:8080',
    locale: 'zh-CN',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { browserName: 'chromium' } }],
})
