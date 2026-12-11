"use client";

import { useState, type FormEvent } from "react";
import { useAuth } from "@/lib/auth";

/** Staff sign-in. The password goes to memory only (see api/client.ts), never to storage. */
export function SignIn() {
  const { signIn } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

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
        className="w-full max-w-sm border border-rule bg-surface p-8"
      >
        <h1 className="text-xl font-semibold">Reconciliation review</h1>
        <p className="mt-1 text-sm text-ink-muted">Sign in with your staff account.</p>

        <label htmlFor="username" className="mt-6 block text-sm font-medium">
          Username
        </label>
        <input
          id="username"
          name="username"
          autoComplete="username"
          required
          className="mt-1 w-full border border-rule bg-paper px-3 py-2"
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
          className="mt-1 w-full border border-rule bg-paper px-3 py-2"
        />

        {error && (
          <p id="signin-error" role="alert" className="mt-4 text-sm text-danger">
            {error}
          </p>
        )}

        <button
          type="submit"
          disabled={busy}
          className="mt-6 w-full bg-accent px-4 py-2 font-medium text-accent-ink transition-opacity hover:opacity-90 disabled:opacity-60"
        >
          {busy ? "Signing in…" : "Sign in"}
        </button>
      </form>
    </main>
  );
}
