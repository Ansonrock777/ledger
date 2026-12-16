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
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:z-10 focus:bg-surface focus:p-3">
        Skip to content
      </a>
      <header className="border-b border-rule bg-surface">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-6 gap-y-2 px-4 pt-2 sm:px-6">
          <span className="pb-2 font-semibold tracking-tight">
            {/* The account book's double rule, the same one that marks every money column. */}
            <span className="money-col pl-2">Ledger reconciliation</span>
          </span>
          <nav aria-label="Main" className="flex gap-1 self-end">
            {NAV.map((item) => {
              const current = item.href === "/" ? pathname === "/" || pathname.startsWith("/breaks") : pathname.startsWith("/suggestions") || pathname.startsWith("/matches");
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={current ? "page" : undefined}
                  className={clsx(
                    "px-3 pt-1.5 pb-3 text-sm",
                    current ? "selected" : "text-ink-muted [@media(hover:hover)]:hover:text-ink",
                  )}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
          <div className="ml-auto flex flex-wrap items-center gap-2 pb-2 text-sm">
            <span className="mr-1 text-ink-muted max-sm:hidden">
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
      <main id="main" className="mx-auto max-w-6xl px-4 py-8 sm:px-6">{children}</main>
    </div>
  );
}
