import { cva, type VariantProps } from "class-variance-authority";
import clsx from "clsx";
import type { ButtonHTMLAttributes, ReactNode } from "react";

/* Buttons press in slightly (feedback), transform only, never "transition: all". */
const button = cva(
  "inline-flex items-center justify-center gap-2 font-medium transition-transform duration-150 ease-[cubic-bezier(0.23,1,0.32,1)] active:scale-[0.97] disabled:pointer-events-none disabled:opacity-60",
  {
    variants: {
      intent: {
        primary: "bg-accent text-accent-ink",
        secondary: "border border-rule bg-surface text-ink [@media(hover:hover)]:hover:bg-paper",
        danger: "border border-danger text-danger bg-surface",
      },
      size: { sm: "px-2.5 py-1 text-sm", md: "px-4 py-2" },
    },
    defaultVariants: { intent: "secondary", size: "md" },
  },
);

export function Button({
  intent,
  size,
  className,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & VariantProps<typeof button>) {
  return <button type="button" className={clsx(button({ intent, size }), className)} {...props} />;
}

/* Status and break types: a coloured mark AND the words, so meaning never rests on colour alone. */
const badge = cva("inline-flex items-center gap-1.5 text-sm whitespace-nowrap", {
  variants: {
    tone: {
      open: "text-open",
      suggested: "text-suggested",
      explained: "text-explained",
      neutral: "text-ink-muted",
      danger: "text-danger",
    },
  },
  defaultVariants: { tone: "neutral" },
});

export type Tone = NonNullable<VariantProps<typeof badge>["tone"]>;

export function Badge({ tone, children }: { tone?: Tone; children: ReactNode }) {
  return (
    <span className={badge({ tone })}>
      <span aria-hidden className="size-2 rounded-full bg-current" />
      {children}
    </span>
  );
}

export function toneOfStatus(status: string | undefined): Tone {
  switch (status) {
    case "OPEN":
      return "open";
    case "EXPLAINED":
    case "CONFIRMED":
      return "explained";
    case "SUGGESTED":
      return "suggested";
    case "REJECTED":
      return "danger";
    default:
      return "neutral";
  }
}

/** A key to press, drawn as a key. */
export function Kbd({ children }: { children: ReactNode }) {
  return <kbd className="border border-b-2 border-rule bg-surface px-1.5 font-mono text-xs text-ink">{children}</kbd>;
}

export function Skeleton({ className }: { className?: string }) {
  return <span aria-hidden className={clsx("block bg-rule/60 motion-safe:animate-pulse", className)} />;
}

/** Says "loading" to screen readers while the skeleton shows it to the eye. */
export function Loading({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div role="status">
      <span className="sr-only">{label}</span>
      {children}
    </div>
  );
}

/** The error state every screen shares: what failed, and a way to try again. */
export function ErrorState({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div role="alert" className="border border-danger/40 bg-surface p-6">
      <p className="font-medium text-danger">{message}</p>
      <Button className="mt-4" onClick={onRetry}>
        Try again
      </Button>
    </div>
  );
}
