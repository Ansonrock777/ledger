"use client";

import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui";
import { useAuth } from "@/lib/auth";
import { useTitle } from "@/lib/title";

/** Staff sign-in. The password goes to memory only (see api/client.ts), never to storage. */
export function SignIn() {
  const { signIn } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  useTitle("Sign in");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError(await signIn(String(form.get("username") ?? ""), String(form.get("password") ?? "")));
    setBusy(false);
  }

  return (
    <main className="grid min-h-screen place-items-center px-4">
      <form
        onSubmit={submit}
        className="w-full max-w-sm border border-t-4 border-rule border-t-accent bg-surface p-8"
      >
        <h1 className="text-2xl font-semibold tracking-tight">Ledger reconciliation</h1>
        <p className="mt-1 text-sm text-ink-muted">Sign in with your staff account.</p>

        <label htmlFor="username" className="mt-6 block text-sm font-medium">
          Username
        </label>
        <input
          id="username"
          name="username"
          autoComplete="username"
          required
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? "signin-error" : undefined}
          className="mt-1 w-full border border-field bg-surface px-3 py-2"
        />

        <label htmlFor="password" className="mt-4 block text-sm font-medium">
          Password
        </label>
        <input
          id="password"
          name="password"
          type="password"
          autoComplete="current-password"
          required
          aria-describedby={error ? "signin-error" : undefined}
          className="mt-1 w-full border border-field bg-surface px-3 py-2"
        />

        {error && (
          <p id="signin-error" role="alert" className="mt-4 text-sm text-danger">
            {error}
          </p>
        )}

        <Button type="submit" intent="primary" className="mt-6 w-full" disabled={busy}>
          {busy ? "Signing in…" : "Sign in"}
        </Button>
      </form>
    </main>
  );
}
