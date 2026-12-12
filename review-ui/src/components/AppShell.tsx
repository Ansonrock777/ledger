"use client";

import clsx from "clsx";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useTheme } from "next-themes";
import type { ReactNode } from "react";
import { SignIn } from "@/components/SignIn";
import { Button } from "@/components/ui";
import { useAuth } from "@/lib/auth";
import { useShortcuts } from "@/lib/shortcuts";

const NAV = [
  { href: "/", label: "Breaks" },
  { href: "/suggestions", label: "Suggestions" },
];

/** Every screen: sign-in first, then a slim header and the page. */
export function AppShell({ children }: { children: ReactNode }) {
  const { me, signOut } = useAuth();
  const pathname = usePathname();
  const { resolvedTheme, setTheme } = useTheme();
  const shortcuts = useShortcuts();

  if (!me) {
    return <SignIn />;
  }
  return (
    <div className="min-h-screen">
      <header className="border-b border-rule bg-surface">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-6 gap-y-2 px-6 py-3">
          <span className="font-semibold">Ledger reconciliation</span>
          <nav aria-label="Main" className="flex gap-1">
            {NAV.map((item) => {
              const current = item.href === "/" ? pathname === "/" || pathname.startsWith("/breaks") : pathname.startsWith("/suggestions") || pathname.startsWith("/matches");
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={current ? "page" : undefined}
                  className={clsx(
                    "px-3 py-1.5 text-sm",
                    current ? "selected" : "text-ink-muted [@media(hover:hover)]:hover:text-ink",
                  )}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
          <div className="ml-auto flex items-center gap-3 text-sm">
            <span className="text-ink-muted">
              Signed in as <span className="text-ink">{me.username}</span>
            </span>
            <Button size="sm" aria-pressed={shortcuts.enabled} onClick={() => shortcuts.setEnabled(!shortcuts.enabled)}>
              Key shortcuts {shortcuts.enabled ? "on" : "off"}
            </Button>
            {resolvedTheme && (
              <Button size="sm" onClick={() => setTheme(resolvedTheme === "dark" ? "light" : "dark")}>
                {resolvedTheme === "dark" ? "Light theme" : "Dark theme"}
              </Button>
            )}
            <Button size="sm" onClick={signOut}>
              Sign out
            </Button>
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-6 py-8">{children}</main>
    </div>
  );
}
