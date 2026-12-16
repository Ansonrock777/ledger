"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { toast } from "sonner";
import { useBreak, useExplainBreak } from "@/api/queries";
import { Comparison } from "@/components/Compare";
import { Badge, Button, ErrorState, Kbd, Loading, Skeleton, toneOfStatus } from "@/components/ui";
import { useShortcuts } from "@/lib/shortcuts";
import { formatMoment, humanize } from "@/lib/format";
import { isTyping } from "@/lib/keys";
import { useTitle } from "@/lib/title";

const MEANING: Record<string, string> = {
  MISSING_IN_LEDGER: "The bank shows this money, but nothing in the ledger matches it.",
  MISSING_AT_BANK: "The ledger booked this money, but the bank statement does not show it.",
  AMOUNT_MISMATCH: "Same reference on both sides, but the amounts differ.",
  DUPLICATE_BANK_LINE: "This bank line repeats one that is already matched: same reference, amount and date.",
  AMBIGUOUS_GROUP: "More than one set of ledger entries may add up to this bank line, so none was chosen.",
};

/**
 * Esc leaves a field, then goes back to the list (asking first if a note is half written); e jumps
 * to the explanation box unless single-key shortcuts are switched off.
 */
function useDetailKeys(back: () => void, focusNote: () => void, unsavedNote: () => boolean) {
  const shortcuts = useShortcuts();
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.metaKey || event.ctrlKey || event.altKey) return;
      if (event.key === "Escape") {
        if (isTyping(event.target)) {
          (event.target as HTMLElement).blur();
        } else if (!unsavedNote() || window.confirm("Discard the explanation you started?")) {
          back();
        }
      } else if (event.key === "e" && shortcuts.enabled && !isTyping(event.target)) {
        event.preventDefault();
        focusNote();
      }
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [back, focusNote, unsavedNote, shortcuts.enabled]);
}

export function BreakDetailView({ id }: { id: number }) {
  const router = useRouter();
  const { data, isPending, isError, error, refetch } = useBreak(id);
  const explain = useExplainBreak(id);
  const breakType = data?.breakInfo?.type;
  useTitle(breakType ? `Break #${id}, ${humanize(breakType)}` : `Break #${id}`);
  const note = useRef<HTMLTextAreaElement>(null);
  const [noteError, setNoteError] = useState<string | null>(null);
  useDetailKeys(
    () => router.push("/"),
    () => note.current?.focus(),
    () => (note.current?.value.trim() ?? "") !== "",
  );

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const text = String(new FormData(event.currentTarget).get("note") ?? "").trim();
    if (!text) {
      setNoteError("Write what happened before saving.");
      note.current?.focus();
      return;
    }
    setNoteError(null);
    try {
      await explain.mutateAsync(text);
      toast.success(`Break #${id} explained`);
    } catch (e) {
      toast.error((e as Error).message);
    }
  }

  // Keep the page (and a half-written note) if only a background refetch failed.
  if (isError && !data) {
    return <ErrorState message={error.message} onRetry={() => refetch()} />;
  }
  if (isPending) {
    return (
      <Loading label="Loading break">
        <Skeleton className="h-7 w-64" />
        <Skeleton className="mt-6 h-48" />
      </Loading>
    );
  }

  const b = data.breakInfo ?? {};
  const candidates = data.candidateEntries ?? [];
  return (
    <article aria-labelledby="break-heading">
      <Link href="/" className="text-sm text-ink-muted [@media(hover:hover)]:hover:text-ink">
        Back to breaks <Kbd>Esc</Kbd>
      </Link>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <h1 id="break-heading" className="text-2xl font-semibold tracking-tight">
          {humanize(b.type ?? "")} <span className="font-mono text-base text-ink-muted">#{b.id}</span>
        </h1>
        <Badge tone={toneOfStatus(b.status)}>{humanize(b.status ?? "")}</Badge>
      </div>
      <p className="mt-1 max-w-prose text-ink-muted">{MEANING[b.type ?? ""]}</p>

      <div className="mt-6">
        <Comparison
          line={b.line}
          entries={
            b.entry
              ? [{ entry: b.entry, title: "Ledger entry" }]
              : candidates.map((c) => ({ entry: c, title: "Possible ledger entry" }))
          }
          noLine="No bank line: the bank has nothing for this ledger entry."
          noEntry="Nothing unmatched in the ledger looks like this line."
        />
        {!b.entry && candidates.length === 20 && (
          <p className="mt-2 text-sm text-ink-muted">Showing the first 20 possible entries only.</p>
        )}
      </div>

      <section aria-labelledby="explain-heading" className="mt-8 max-w-2xl">
        <h2 id="explain-heading" className="font-medium">
          Explanation
        </h2>
        {b.status === "EXPLAINED" ? (
          <div className="mt-2 border border-rule bg-surface p-4">
            {/* Rendered as text, never as HTML. */}
            <p className="whitespace-pre-wrap">{b.note}</p>
            <p className="mt-2 text-sm text-ink-muted">
              By {b.explainedByName}
              {b.explainedAt && `, ${formatMoment(b.explainedAt)}`}
            </p>
          </div>
        ) : (
          <form onSubmit={submit} className="mt-2" noValidate>
            <label htmlFor="note" className="text-sm text-ink-muted">
              What happened, and what was done about it (required). Press <Kbd>e</Kbd> to jump
              here.
            </label>
            <textarea
              ref={note}
              id="note"
              name="note"
              rows={4}
              maxLength={1000}
              required
              aria-invalid={noteError ? true : undefined}
              aria-describedby={noteError ? "note-error" : undefined}
              className="mt-1 block w-full border border-field bg-surface p-3"
            />
            {noteError && (
              <p id="note-error" role="alert" className="text-sm text-danger">
                {noteError}
              </p>
            )}
            <Button type="submit" intent="primary" className="mt-3" disabled={explain.isPending}>
              {explain.isPending ? "Saving…" : "Save explanation"}
            </Button>
          </form>
        )}
      </section>
    </article>
  );
}
