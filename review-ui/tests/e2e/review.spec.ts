import AxeBuilder from "@axe-core/playwright";
import { expect, type Page, test } from "@playwright/test";

/**
 * M8.4: log in, open a break, explain it, with an automatic accessibility check (axe, WCAG 2.2 AA)
 * on every page. Needs the throwaway stack (scripts/review-stack.ps1) and the UI (npm run dev).
 * Each run explains one open break, so a fresh stack allows 8 runs.
 */
const STAFF = process.env.E2E_STAFF_USER ?? "staff";
const PASSWORD = process.env.E2E_STAFF_PASSWORD ?? "e2e-staff-pw"; // test value of the throwaway stack

async function expectNoAxeViolations(page: Page, name: string) {
  const result = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"])
    .analyze();
  const summary = result.violations.map(
    (v) => `${v.id}: ${v.help} -> ${v.nodes.map((n) => `${n.target.join(" ")} ${n.failureSummary ?? ""}`).join("; ")}`,
  );
  expect(summary, `axe violations on ${name}`).toEqual([]);
}

test("log in, open a break, explain it (dark theme)", async ({ page }) => {
  // Playwright defaults to light; this test checks the dark tokens, the next one the light ones.
  await page.emulateMedia({ colorScheme: "dark" });
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Ledger reconciliation" })).toBeVisible();
  await expectNoAxeViolations(page, "sign-in");

  await page.getByLabel("Username").fill(STAFF);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in" }).click();

  await expect(page.getByRole("heading", { name: "Breaks" })).toBeVisible();
  const firstBreak = page.locator("tbody a").first();
  await expect(firstBreak).toBeVisible();
  await expectNoAxeViolations(page, "breaks list");

  // Keyboard path: j focuses the first row, Enter opens it.
  await page.keyboard.press("j");
  await expect(firstBreak).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL(/\/breaks\/\d+$/);
  await expect(page.getByRole("heading", { name: "Explanation" })).toBeVisible();
  await expectNoAxeViolations(page, "break detail");

  // e jumps to the explanation; an empty note is refused, a real one is saved.
  await page.keyboard.press("e");
  const note = page.getByRole("textbox", { name: /What happened/ });
  await expect(note).toBeFocused();
  await page.getByRole("button", { name: "Save explanation" }).click();
  await expect(page.locator("#note-error")).toHaveText("Write what happened before saving.");

  const text = `Checked with the bank by phone (e2e ${Date.now()}).`;
  await note.fill(text);
  await page.getByRole("button", { name: "Save explanation" }).click();
  await expect(page.getByText(/Break #\d+ explained/)).toBeVisible();
  // Let the toast finish fading in: half-transparent text would be measured mid-animation.
  await expect(page.locator("[data-sonner-toast]").first()).toHaveCSS("opacity", "1");
  await expect(page.getByText(text)).toBeVisible();
  await expect(page.getByText("Explained", { exact: true })).toBeVisible();
  await expectNoAxeViolations(page, "explained break");

  // Esc goes back to the list.
  await page.keyboard.press("Escape");
  await expect(page.getByRole("heading", { name: "Breaks" })).toBeVisible();
});

test("light theme passes the same accessibility check", async ({ page }) => {
  await page.emulateMedia({ colorScheme: "light" });
  await page.goto("/");
  await expectNoAxeViolations(page, "sign-in (light)");
  await page.getByLabel("Username").fill(STAFF);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in" }).click();
  // "All", so this test works whether or not open breaks are left.
  await page.getByRole("button", { name: "All", exact: true }).click();
  await expect(page.locator("tbody a").first()).toBeVisible();
  await expectNoAxeViolations(page, "breaks list (light)");

  await page.locator("tbody a").first().click();
  await expect(page.getByRole("heading", { name: "Explanation" })).toBeVisible();
  await expectNoAxeViolations(page, "break detail (light)");

  await page.getByRole("link", { name: "Suggestions" }).click();
  await expect(page.getByRole("heading", { name: "Suggestions" })).toBeVisible();
  await expectNoAxeViolations(page, "suggestions (light)");
});

test("confirm and reject a suggestion", async ({ page }) => {
  // The suggestion is faked (decisions are final, so real ones would run out); the sign-in is real.
  const entry = { id: 5, transferId: 5, kind: "DEPOSIT", bankReference: "INV-1023", amountPaise: 25_000, customerAccountId: 2, bookedAt: "2026-12-11T06:00:00Z" };
  const line = { id: 7, statementId: 1, bankLineId: "S3", valueDate: "2026-12-11", amountPaise: 25_000, reference: "INV-1032" };
  const match = { id: 1, runId: 1, rule: "FUZZY_REF", status: "SUGGESTED", line, entries: [entry], createdAt: "2026-12-11T07:00:00Z" };
  const decisions: string[] = [];
  await page.route(/:8080\/matches/, async (route) => {
    const url = new URL(route.request().url());
    if (route.request().method() === "POST") decisions.push(url.pathname);
    await route.fulfill({
      json: url.pathname === "/matches" ? [match] : match,
      headers: { "Access-Control-Allow-Origin": "*" },
    });
  });

  await page.goto("/");
  await page.getByLabel("Username").fill(STAFF);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.getByRole("button", { name: "Sign in" }).click();
  for (const [button, toast] of [
    ["Confirm match", "Match #1 confirmed"],
    ["Reject match", "Match #1 rejected"],
  ]) {
    await page.getByRole("link", { name: "Suggestions" }).click();
    await page.getByRole("link", { name: "Suggestion #1" }).click();
    await expect(page.getByRole("button", { name: button })).toBeVisible();
    await expectNoAxeViolations(page, "suggestion detail");
    await page.getByRole("button", { name: button }).click();
    await expect(page.getByText(toast)).toBeVisible();
    await expect(page.getByRole("heading", { name: "Suggestions" })).toBeVisible();
    // A toast that is fading in or out would fail the next contrast check; it closes itself after 4 s.
    await expect(page.locator("[data-sonner-toast]")).toHaveCount(0, { timeout: 10_000 });
  }
  expect(decisions).toEqual(["/matches/1/confirm", "/matches/1/reject"]);
});
