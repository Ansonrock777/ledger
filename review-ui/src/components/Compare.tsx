import clsx from "clsx";
import type { ReactNode } from "react";
import type { BankLineView, BookEntryView } from "@/api/queries";
import { differences, entryDay } from "@/lib/compare";
import { formatDate, formatMoment, humanize } from "@/lib/format";
import { formatPaise } from "@/lib/money";

/* One set of columns for header and rows, so bank and ledger values sit under each other. */
const COLUMNS = "md:grid md:grid-cols-[minmax(0,1.4fr)_minmax(0,1.2fr)_minmax(0,1.2fr)_minmax(10rem,1fr)]";

type EntryRow = { entry: BookEntryView; title: string };

/**
 * The bank line and the ledger entries as rows of one account-book table. A value that disagrees
 * with the bank line is highlighted and says so in words. On narrow screens each row becomes a
 * labelled list.
 */
export function Comparison({
  line,
  entries,
  noLine,
  noEntry,
}: {
  line?: BankLineView;
  entries: EntryRow[];
  noLine?: string;
  noEntry?: string;
}) {
  return (
    <div className="border border-rule bg-surface">
      <div aria-hidden className={clsx(COLUMNS, "hidden border-b border-rule text-sm font-medium text-ink-muted")}>
        <span className="px-4 py-2">Source</span>
        <span className="px-4 py-2">Date</span>
        <span className="px-4 py-2">Reference</span>
        <span className="money-col px-4 py-2 text-right">Amount</span>
      </div>

      {line ? (
        <Row
          label="Bank statement line"
          title="Bank statement"
          meta={`line ${line.bankLineId}, statement ${line.statementId}`}
          detail={line.description}
          date={line.valueDate ? formatDate(line.valueDate) : "none"}
          reference={line.reference || "none"}
          amount={formatPaise(line.amountPaise ?? 0)}
          bank
        />
      ) : (
        noLine && <p className="border-b border-dashed border-rule px-4 py-4 text-sm text-ink-muted last:border-0">{noLine}</p>
      )}

      {entries.map(({ entry, title }) => {
        const diff = line
          ? differences(
              { amountPaise: line.amountPaise, date: line.valueDate, reference: line.reference },
              { amountPaise: entry.amountPaise, date: entryDay(entry.bookedAt), reference: entry.bankReference },
            )
          : { amount: false, date: false, reference: false };
        return (
          <Row
            key={entry.id}
            label={`${title} ${entry.id}`}
            title={title}
            meta={`entry ${entry.id}, transfer ${entry.transferId}${
              entry.customerAccountId === undefined ? "" : `, account ${entry.customerAccountId}`
            }`}
            detail={humanize(entry.kind ?? "")}
            date={entry.bookedAt ? formatMoment(entry.bookedAt) : "not booked"}
            reference={entry.bankReference || "none"}
            amount={formatPaise(entry.amountPaise ?? 0)}
            differs={diff}
          />
        );
      })}

      {entries.length === 0 && noEntry && <p className="px-4 py-4 text-sm text-ink-muted">{noEntry}</p>}
    </div>
  );
}

function Row({
  label,
  title,
  meta,
  detail,
  date,
  reference,
  amount,
  differs,
  bank,
}: {
  label: string;
  title: string;
  meta: string;
  detail?: string | null;
  date: string;
  reference: string;
  amount: string;
  differs?: { amount: boolean; date: boolean; reference: boolean };
  bank?: boolean;
}) {
  return (
    // The bank line is the yardstick: a tinted row with a heavier rule under it.
    <section
      aria-label={label}
      className={clsx(COLUMNS, "border-b last:border-0", bank ? "border-b-2 border-ink-muted bg-paper" : "border-rule")}
    >
      <div className="px-4 py-3">
        <h2 className="font-medium">{title}</h2>
        <p className="font-mono text-xs text-ink-muted">{meta}</p>
        {detail && <p className="mt-1 text-sm text-ink-muted">{detail}</p>}
      </div>
      <dl className="contents text-sm">
        <Cell label={bank ? "Value date" : "Booked"} differs={differs?.date}>
          {date}
        </Cell>
        <Cell label="Reference" differs={differs?.reference} className="font-mono break-all">
          {reference}
        </Cell>
        <Cell label="Amount" differs={differs?.amount} className="money-col md:text-right" numeric>
          {amount}
        </Cell>
      </dl>
    </section>
  );
}

function Cell({
  label,
  differs,
  numeric,
  className,
  children,
}: {
  label: string;
  differs?: boolean;
  numeric?: boolean;
  className?: string;
  children: ReactNode;
}) {
  return (
    <div
      className={clsx(
        "flex justify-between gap-4 px-4 py-1.5 md:block md:py-3",
        differs && "bg-highlight",
        className,
      )}
    >
      <dt className="font-sans text-ink-muted md:sr-only">{label}</dt>
      <dd className={clsx("text-right", !numeric && "md:text-left")}>
        <span className={clsx(numeric && "num text-base font-medium")}>{children}</span>
        {differs && <span className="block font-sans text-xs text-ink-muted">differs from the bank</span>}
      </dd>
    </div>
  );
}
