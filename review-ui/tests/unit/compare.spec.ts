import { expect, test } from "@playwright/test";
import { differences, normalizeReference } from "../../src/lib/compare";
import { formatDate, humanize, kolkataDay } from "../../src/lib/format";

test("references compare like the engine compares them", () => {
  expect(normalizeReference("inv-1023 ")).toBe("INV1023");
  expect(normalizeReference("I.N.V/10_23")).toBe("INV1023");
  expect(normalizeReference(null)).toBe("");
});

test("differences between a bank line and an entry", () => {
  const line = { amountPaise: 329_500, date: "2026-12-11", reference: "INV-3300" };
  expect(differences(line, { amountPaise: 330_000, date: "2026-12-11", reference: "inv 3300" })).toEqual({
    amount: true,
    date: false,
    reference: false,
  });
  expect(differences(line, line)).toEqual({ amount: false, date: false, reference: false });
});

test("dates are Kolkata days", () => {
  // 18:30 UTC is midnight in Kolkata: already the next day there.
  expect(kolkataDay("2026-12-10T18:30:00Z")).toBe("2026-12-11");
  expect(kolkataDay("2026-12-10T18:29:59Z")).toBe("2026-12-10");
  expect(formatDate("2026-12-11")).toBe("11 Dec 2026");
  expect(humanize("MISSING_IN_LEDGER")).toBe("Missing in ledger");
});

test("rule names for people", async () => {
  const { ruleLabel } = await import("../../src/lib/format");
  expect(ruleLabel("FUZZY_REF")).toBe("Similar reference");
  expect(ruleLabel("AMOUNT_DATE")).toBe("Amount and date");
});
