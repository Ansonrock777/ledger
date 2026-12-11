const DAY = new Intl.DateTimeFormat("en-IN", { day: "numeric", month: "short", year: "numeric", timeZone: "Asia/Kolkata" });
const MOMENT = new Intl.DateTimeFormat("en-IN", {
  day: "numeric",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  timeZone: "Asia/Kolkata",
});

/** "2026-12-11" (a bank value date, no time zone) -> "11 Dec 2026". */
export function formatDate(isoDate: string): string {
  return DAY.format(new Date(`${isoDate}T12:00:00+05:30`));
}

/** An instant from the API -> "11 Dec 2026, 09:30 pm" in Kolkata time. */
export function formatMoment(instant: string): string {
  return MOMENT.format(new Date(instant));
}

/** The Kolkata calendar day of an instant, as "2026-12-11" (to compare with a bank value date). */
export function kolkataDay(instant: string): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata" }).format(new Date(instant));
}

const RULES: Record<string, string> = {
  EXACT: "Exact",
  AMOUNT_DATE: "Amount and date",
  FUZZY_REF: "Similar reference",
  GROUP: "Group",
};

/** How a match was found, in words a reviewer uses. */
export function ruleLabel(rule: string): string {
  return RULES[rule] ?? humanize(rule);
}

/** Break and rule names for people: MISSING_IN_LEDGER -> "Missing in ledger". */
export function humanize(code: string): string {
  const words = code.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}
