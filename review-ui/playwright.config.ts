import { defineConfig, devices } from "@playwright/test";

/**
 * Two projects: "unit" runs plain TypeScript tests (no browser, no server); "e2e" drives the real
 * UI against a running API (see tests/e2e/README in M8.4).
 */
export default defineConfig({
  forbidOnly: !!process.env.CI,
  reporter: "list",
  projects: [
    { name: "unit", testDir: "tests/unit" },
    {
      name: "e2e",
      testDir: "tests/e2e",
      use: {
        ...devices["Desktop Chrome"],
        // The Chrome already on the machine (no browser download); CI can set PW_CHANNEL="chromium".
        channel: process.env.PW_CHANNEL ?? "chrome",
        baseURL: process.env.UI_URL ?? "http://localhost:3000",
      },
    },
  ],
});
