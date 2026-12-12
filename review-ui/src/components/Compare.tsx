import clsx from "clsx";
import type { ReactNode } from "react";
import type { BankLineView, BookEntryView } from "@/api/queries";
import { differences, entryDay } from "@/lib/compare";
import { formatDate, formatMoment, humanize } from "@/lib/format";
import { formatPaise } from "@/lib/money";

type Row = { label: string; value: ReactNode; mono?: boolean; numeric?: boolean; differs?: boolean };

/** A labelled list of fields; a field that disagrees with the bank line is marked in words too. */
function Fields({ rows }: { rows: Row[] }) {
  return (
    <dl className="grid grid-cols-[8rem_1fr] text-sm">
      {rows.map((r) => (
        <div key={r.label} className="contents">
          <dt className="border-t border-rule py-2 text-ink-muted">{r.label}</dt>
          <dd
            className={clsx(
              "border-t border-rule py-2",
              r.mono && "font-mono",
              r.numeric && "num pr-2",
              // The words below carry the meaning; the fill and the left mark help the eye.
              r.differs && "bg-highlight pl-2 shadow-[inset_3px_0_0_var(--open)]",
            )}
          >
            {r.value}
            {r.differs && <span className="ml-2 font-sans text-xs text-ink-muted">differs from the bank</span>}
          </dd>
        </div>
      ))}
    </dl>
  );
}

export function BankLineCard({ line }: { line: BankLineView }) {
  return (
    <section aria-label="Bank statement line" className="border border-rule bg-surface p-4">
      <h2 className="font-medium">Bank statement</h2>
      <p className="font-mono text-xs text-ink-muted">
        line {line.bankLineId}, statement {line.statementId}
      </p>
      <div className="mt-3">
        <Fields
          rows={[
            { label: "Value date", value: line.valueDate ? formatDate(line.valueDate) : "none" },
            { label: "Amount", value: formatPaise(line.amountPaise ?? 0), numeric: true },
            { label: "Reference", value: line.reference || "none", mono: true },
            { label: "Description", value: line.description || "none" },
          ]}
        />
      </div>
    </section>
  );
}

export function EntryCard({
  entry,
  line,
  title = "Ledger entry",
}: {
  entry: BookEntryView;
  line?: BankLineView;
  title?: string;
}) {
  const day = entryDay(entry.bookedAt);
  const diff = line
    ? differences(
        { amountPaise: line.amountPaise, date: line.valueDate, reference: line.reference },
        { amountPaise: entry.amountPaise, date: day, reference: entry.bankReference },
      )
    : { amount: false, date: false, reference: false };
  return (
    <section aria-label={`${title} ${entry.id}`} className="border border-rule bg-surface p-4">
      <h2 className="font-medium">{title}</h2>
      <p className="font-mono text-xs text-ink-muted">
        entry {entry.id}, transfer {entry.transferId}
        {entry.customerAccountId !== undefined && `, account ${entry.customerAccountId}`}
      </p>
      <div className="mt-3">
        <Fields
          rows={[
            { label: "Booked", value: entry.bookedAt ? formatMoment(entry.bookedAt) : "not booked", differs: diff.date },
            {
              label: "Amount",
              value: formatPaise(entry.amountPaise ?? 0),
              numeric: true,
              differs: diff.amount,
            },
            { label: "Reference", value: entry.bankReference || "none", mono: true, differs: diff.reference },
            { label: "Kind", value: humanize(entry.kind ?? "") },
          ]}
        />
      </div>
    </section>
  );
}
