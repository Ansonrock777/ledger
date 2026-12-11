import { kolkataDay } from "./format";

/** Same rule as the engine's References.normalize: uppercase letters and digits only. */
export function normalizeReference(reference: string | null | undefined): string {
  return (reference ?? "").replace(/[^\p{L}\p{N}]/gu, "").toUpperCase();
}

export type Side = { amountPaise?: number; date?: string; reference?: string | null };

/** Which fields of a bank line and a ledger entry disagree, so the detail view can mark them. */
export function differences(line: Side, entry: Side) {
  return {
    amount: line.amountPaise !== entry.amountPaise,
    date: (line.date ?? "") !== (entry.date ?? ""),
    reference: normalizeReference(line.reference) !== normalizeReference(entry.reference),
  };
}

/** A ledger entry's booking instant as the bank-comparable day. */
export function entryDay(bookedAt: string | undefined): string | undefined {
  return bookedAt ? kolkataDay(bookedAt) : undefined;
}
