"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef } from "react";
import { toast } from "sonner";
import { useDecideMatch, useMatch, useSuggestions } from "@/api/queries";
import { BankLineCard, EntryCard } from "@/components/Compare";
import { Badge, Button, ErrorState, Loading, Skeleton, toneOfStatus } from "@/components/ui";
import { useShortcuts } from "@/lib/shortcuts";
import { formatDate, humanize, ruleLabel } from "@/lib/format";
import { isTyping } from "@/lib/keys";
import { formatPaise } from "@/lib/money";

/** Likely typos the engine would not decide alone: a person confirms or rejects each one. */
export function SuggestionsList() {
  const { data, isPending, isError, error, refetch } = useSuggestions();
  const links = useRef<(HTMLAnchorElement | null)[]>([]);
  const count = data?.length ?? 0;
  const shortcuts = useShortcuts();

  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (!shortcuts.enabled || isTyping(event.target) || event.metaKey || event.ctrlKey || event.altKey) return;
      if (event.key !== "j" && event.key !== "k") return;
      event.preventDefault();
      const current = links.current.findIndex((l) => l === document.activeElement);
      const next = current === -1 ? 0 : Math.min(count - 1, Math.max(0, current + (event.key === "j" ? 1 : -1)));
      links.current[next]?.focus();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [count, shortcuts.enabled]);

  return (
    <section aria-labelledby="suggestions-heading">
      <title>Suggestions · Ledger reconciliation</title>
      <h1 id="suggestions-heading" className="text-xl font-semibold">
        Suggestions
      </h1>
      <p className="mt-1 text-sm text-ink-muted">
        Bank lines and ledger entries with the same amount and a reference that looks like a typo. Nothing moves until
        you confirm.
      </p>
      <div className="mt-6 border border-rule bg-surface">
        {isError && (
          <div className="p-6">
            <ErrorState message={error.message} onRetry={() => refetch()} />
          </div>
        )}
        {isPending && (
          <Loading label="Loading suggestions">
            {Array.from({ length: 3 }, (_, i) => (
              <div key={i} className="border-b border-rule p-4 last:border-0">
                <Skeleton className="h-4 w-2/3" />
              </div>
            ))}
          </Loading>
        )}
        {data && data.length === 0 && (
          <p className="px-4 py-12 text-center text-ink-muted">No suggestions waiting for a decision.</p>
        )}
        {data && data.length > 0 && (
          <ul>
            {data.map((m, i) => (
              <li
                key={m.id}
                className="grid grid-cols-1 gap-y-1 border-b border-rule px-4 py-3 last:border-0 md:grid-cols-[9rem_minmax(0,1fr)_7rem_11rem] md:items-center md:gap-x-4 md:py-0"
              >
                <Link
                  ref={(el) => {
                    links.current[i] = el;
                  }}
                  href={`/matches/${m.id}`}
                  className="font-medium"
                >
                  Suggestion #{m.id}
                </Link>
                <span className="font-mono text-sm break-all">
                  {m.line?.reference} <span className="text-ink-muted">vs</span>{" "}
                  {m.entries?.map((e) => e.bankReference).join(", ")}
                </span>
                <span className="text-sm text-ink-muted">{m.line?.valueDate && formatDate(m.line.valueDate)}</span>
                <span className="num md:money-col md:py-3 md:pl-3">{formatPaise(m.line?.amountPaise ?? 0)}</span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}

export function MatchDetailView({ id }: { id: number }) {
  const router = useRouter();
  const { data, isPending, isError, error, refetch } = useMatch(id);
  const decide = useDecideMatch(id);

  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape" && !isTyping(event.target)) router.push("/suggestions");
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [router]);

  async function run(decision: "confirm" | "reject") {
    try {
      await decide.mutateAsync(decision);
      toast.success(decision === "confirm" ? `Match #${id} confirmed` : `Match #${id} rejected`);
      router.push("/suggestions");
    } catch (e) {
      toast.error((e as Error).message);
    }
  }

  if (isError) return <ErrorState message={error.message} onRetry={() => refetch()} />;
  if (isPending) {
    return (
      <Loading label="Loading suggestion">
        <div className="grid gap-4 md:grid-cols-2">
          <Skeleton className="h-56" />
          <Skeleton className="h-56" />
        </div>
      </Loading>
    );
  }

  return (
    <article aria-labelledby="match-heading">
      <title>{`Suggestion #${data.id} · Ledger reconciliation`}</title>
      <Link href="/suggestions" className="text-sm text-ink-muted [@media(hover:hover)]:hover:text-ink">
        Back to suggestions <kbd className="font-mono">Esc</kbd>
      </Link>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <h1 id="match-heading" className="text-xl font-semibold">
          {ruleLabel(data.rule ?? "")} match <span className="font-mono text-base text-ink-muted">#{data.id}</span>
        </h1>
        <Badge tone={toneOfStatus(data.status)}>{humanize(data.status ?? "")}</Badge>
      </div>
      <div className="mt-6 grid items-start gap-4 md:grid-cols-2">
        {data.line && <BankLineCard line={data.line} />}
        <div className="grid gap-4">
          {data.entries?.map((e) => <EntryCard key={e.id} entry={e} line={data.line} />)}
        </div>
      </div>
      {data.status === "SUGGESTED" && (
        <div className="mt-8 flex flex-wrap gap-3">
          <Button intent="primary" disabled={decide.isPending} onClick={() => run("confirm")}>
            Confirm match
          </Button>
          <Button intent="danger" disabled={decide.isPending} onClick={() => run("reject")}>
            Reject match
          </Button>
        </div>
      )}
    </article>
  );
}
