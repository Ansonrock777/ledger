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
const PARTS = new Intl.DateTimeFormat("en-US", {
  timeZone: "Asia/Kolkata",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

export function kolkataDay(instant: string): string {
  // Built from parts, not from a locale's printed form (which can change between ICU versions).
  const part = (type: string) => PARTS.formatToParts(new Date(instant)).find((p) => p.type === type)?.value;
  return `${part("year")}-${part("month")}-${part("day")}`;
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
