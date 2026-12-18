import { defineConfig } from '@playwright/test'
export default defineConfig({ testDir: './tests', use: { baseURL: 'http://localhost:5173', channel: 'msedge' }, webServer: { command: 'npm.cmd run dev', url: 'http://localhost:5173', reuseExistingServer: true } })
