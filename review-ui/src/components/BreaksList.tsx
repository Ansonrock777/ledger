"use client";

import clsx from "clsx";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useRef, useState } from "react";
import { type BreakView, useBreaks } from "@/api/queries";
import { Badge, Button, ErrorState, Skeleton, toneOfStatus } from "@/components/ui";
import { useShortcuts } from "@/lib/shortcuts";
import { formatDate, humanize, kolkataDay } from "@/lib/format";
import { isTyping } from "@/lib/keys";
import { useTitle } from "@/lib/title";
import { formatPaise } from "@/lib/money";

const TYPES = ["MISSING_IN_LEDGER", "MISSING_AT_BANK", "AMOUNT_MISMATCH", "DUPLICATE_BANK_LINE", "AMBIGUOUS_GROUP"];
const STATUSES = [
  { value: "OPEN", label: "Open" },
  { value: "EXPLAINED", label: "Explained" },
  { value: undefined, label: "All" },
] as const;

/** The day a break is about: the bank's value date, or the day the ledger entry was booked. */
function dayOf(b: BreakView): string {
  return b.line?.valueDate ?? (b.entry?.bookedAt ? kolkataDay(b.entry.bookedAt) : "");
}

function amountOf(b: BreakView): number | undefined {
  return b.line?.amountPaise ?? b.entry?.amountPaise;
}

function referenceOf(b: BreakView): string {
  return b.line?.reference || b.entry?.bankReference || "";
}

export function BreaksList() {
  const router = useRouter();
  const [status, setStatus] = useState<string | undefined>("OPEN");
  const [type, setType] = useState<string | undefined>(undefined);
  const { data, isPending, isError, error, refetch } = useBreaks(status, type);
  useTitle("Breaks");
  const links = useRef<(HTMLAnchorElement | null)[]>([]);
  const shortcuts = useShortcuts();

  const rows = useMemo(
    () =>
      [...(data?.items ?? [])].sort(
        (a, b) => dayOf(b).localeCompare(dayOf(a)) || (b.id ?? 0) - (a.id ?? 0),
      ),
    [data],
  );
  const counts = data?.counts ?? {};

  // j / k move between rows, Enter opens (the row's link is focused, so Enter is native).
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (!shortcuts.enabled || isTyping(event.target) || event.metaKey || event.ctrlKey || event.altKey) return;
      if (event.key !== "j" && event.key !== "k") return;
      event.preventDefault();
      const current = links.current.findIndex((link) => link === document.activeElement);
      const next =
        current === -1 ? 0 : Math.min(rows.length - 1, Math.max(0, current + (event.key === "j" ? 1 : -1)));
      links.current[next]?.focus();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [rows.length, shortcuts.enabled]);

  return (
    <section aria-labelledby="breaks-heading">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 id="breaks-heading" className="text-xl font-semibold">
            Breaks
          </h1>
          <p className="mt-1 text-sm text-ink-muted">
            What the bank and the ledger disagree on. <kbd className="font-mono">j</kbd>/<kbd className="font-mono">k</kbd> to
            move, <kbd className="font-mono">Enter</kbd> to open.
          </p>
        </div>
        <div role="group" aria-label="Status" className="flex border border-rule bg-surface">
          {STATUSES.map((s) => (
            <button
              key={s.label}
              type="button"
              aria-pressed={status === s.value}
              onClick={() => setStatus(s.value)}
              className={clsx(
                "px-3 py-1.5 text-sm",
                status === s.value ? "selected" : "text-ink-muted [@media(hover:hover)]:hover:text-ink",
              )}
            >
              {s.label}
              {s.value && (
                <>
                  {" "}
                  <span className="num ml-1">{counts[s.value] ?? 0}</span>
                </>
              )}
            </button>
          ))}
        </div>
      </div>

      <div role="group" aria-label="Open breaks by type" className="mt-6 flex flex-wrap gap-2">
        <TypeFilter label="All types" active={type === undefined} onClick={() => setType(undefined)} />
        {TYPES.map((t) => (
          <TypeFilter
            key={t}
            label={humanize(t)}
            count={counts[`OPEN_${t}`] ?? 0}
            active={type === t}
            onClick={() => setType(type === t ? undefined : t)}
          />
        ))}
      </div>

      {rows.length === 200 && (
        <p className="mt-4 text-sm text-ink-muted">Showing the newest 200 breaks only.</p>
      )}

      {isError && !data ? (
        <div className="mt-6">
          <ErrorState message={error.message} onRetry={() => refetch()} />
        </div>
      ) : (
        <div className="mt-6 overflow-x-auto border border-rule bg-surface">
          {isPending && <span role="status" className="sr-only">Loading breaks</span>}
          <table className="w-full border-collapse text-sm" aria-busy={isPending}>
            <caption className="sr-only">Breaks, newest date first</caption>
            <thead>
              <tr className="border-b border-rule text-left text-ink-muted">
                <th scope="col" className="px-4 py-2 font-medium">Break</th>
                <th scope="col" className="px-4 py-2 font-medium">Date</th>
                <th scope="col" className="px-4 py-2 font-medium">Reference</th>
                <th scope="col" className="money-col px-4 py-2 text-right font-medium">Amount</th>
                <th scope="col" className="px-4 py-2 font-medium">Status</th>
              </tr>
            </thead>
            <tbody>
              {isPending &&
                Array.from({ length: 6 }, (_, i) => (
                  <tr key={i} aria-hidden className="border-b border-rule last:border-0">
                    {Array.from({ length: 5 }, (_, j) => (
                      <td key={j} className={clsx("px-4 py-3", j === 3 && "money-col")}>
                        <Skeleton className="h-4 w-24" />
                      </td>
                    ))}
                  </tr>
                ))}
              {!isPending && rows.length === 0 && (
                <tr>
                  <td colSpan={5} className="px-4 py-12 text-center text-ink-muted">
                    {status === "OPEN"
                      ? "No open breaks. Upload a bank statement and run a reconciliation to check for new ones."
                      : "No breaks match these filters."}
                  </td>
                </tr>
              )}
              {rows.map((b, i) => {
                const amount = amountOf(b);
                return (
                  <tr
                    key={b.id}
                    onClick={() => router.push(`/breaks/${b.id}`)}
                    className="cursor-pointer border-b border-rule last:border-0 [@media(hover:hover)]:hover:bg-paper"
                  >
                    <td className="px-4 py-3">
                      <Link
                        ref={(el) => {
                          links.current[i] = el;
                        }}
                        href={`/breaks/${b.id}`}
                        className="font-medium"
                        onClick={(e) => e.stopPropagation()}
                      >
                        {humanize(b.type ?? "")}
                        <span className="ml-2 font-mono text-xs font-normal text-ink-muted">#{b.id}</span>
                      </Link>
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap">{dayOf(b) ? formatDate(dayOf(b)) : <span className="text-ink-muted">none</span>}</td>
                    <td className="max-w-56 truncate px-4 py-3 font-mono" title={referenceOf(b)}>
                      {referenceOf(b) || <span className="text-ink-muted">none</span>}
                    </td>
                    <td className="money-col num px-4 py-3">{amount === undefined ? <span className="text-ink-muted">none</span> : formatPaise(amount)}</td>
                    <td className="px-4 py-3">
                      <Badge tone={toneOfStatus(b.status)}>{humanize(b.status ?? "")}</Badge>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

function TypeFilter({
  label,
  count,
  active,
  onClick,
}: {
  label: string;
  count?: number;
  active: boolean;
  onClick: () => void;
}) {
  return (
    <Button size="sm" aria-pressed={active} onClick={onClick} className={clsx(active && "selected")}>
      {label}
      {count !== undefined && <span className="num text-ink-muted">{count}</span>}
    </Button>
  );
}
