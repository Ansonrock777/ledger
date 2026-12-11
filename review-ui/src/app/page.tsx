"use client";

import { SignIn } from "@/components/SignIn";
import { useAuth } from "@/lib/auth";

export default function Home() {
  const { me, signOut } = useAuth();
  if (!me) {
    return <SignIn />;
  }
  return (
    <main className="mx-auto max-w-3xl px-6 py-10">
      <h1 className="text-xl font-semibold">Signed in</h1>
      <p className="mt-2 text-ink-muted">
        {me.username} ({me.role}), user {me.id}
      </p>
      <button type="button" onClick={signOut} className="mt-6 border border-rule px-3 py-1.5">
        Sign out
      </button>
    </main>
  );
}
