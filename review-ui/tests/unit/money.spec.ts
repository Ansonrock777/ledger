import { expect, test } from "@playwright/test";
import { formatPaise } from "../../src/lib/money";

test("paise become rupees with lakh grouping and two decimals", () => {
  expect(formatPaise(15_000_000)).toBe("₹1,50,000.00");
  expect(formatPaise(1)).toBe("₹0.01");
  expect(formatPaise(0)).toBe("₹0.00");
  expect(formatPaise(-250_050)).toBe("-₹2,500.50");
  expect(formatPaise(12_345_678_901)).toBe("₹12,34,56,789.01");
});

test("amounts beyond float precision are still exact", () => {
  // 2^53 + 1 paise cannot be represented as a double; as a bigint it formats exactly.
  expect(formatPaise(9_007_199_254_740_993n)).toBe("₹9,00,71,99,25,47,409.93");
});
