import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './e2e', testMatch: 'm09-credit.spec.js', workers: 1,
  use: { baseURL: 'http://127.0.0.1:15179', browserName: 'chromium', launchOptions: {
    executablePath: process.env.BROWSER_PATH || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
  } },
  webServer: [
    { command: 'java -jar ../backend/target/campusmarket-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo --server.port=18089 "--spring.datasource.url=jdbc:h2:mem:m09browser;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1" --d.scheduler.enabled=false',
      url: 'http://127.0.0.1:18089/api/v1/health', timeout: 60000, reuseExistingServer: false },
    { command: 'npm run dev -- --config vite.m09.config.js --port 15179 --strictPort',
      url: 'http://127.0.0.1:15179', reuseExistingServer: false }
  ],
  reporter: 'list'
})
