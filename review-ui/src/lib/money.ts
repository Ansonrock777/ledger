const INR = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" });

/**
 * Whole paise (the API's integer amountPaise) as rupees with Indian digit grouping:
 * 15000000 -> "₹1,50,000.00". Works on the digits as a string, never on a float, so no amount is
 * ever rounded (Intl.NumberFormat formats a decimal string exactly).
 */
export function formatPaise(paise: number | bigint): string {
  const value = BigInt(paise);
  const negative = value < 0n;
  const abs = negative ? -value : value;
  const rupees = abs / 100n;
  const rest = (abs % 100n).toString().padStart(2, "0");
  return INR.format(`${negative ? "-" : ""}${rupees}.${rest}` as unknown as number);
}
