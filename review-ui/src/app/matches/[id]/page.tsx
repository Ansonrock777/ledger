"use client";

import { useParams } from "next/navigation";
import { Suspense } from "react";
import { AppShell } from "@/components/AppShell";
import { MatchDetailView } from "@/components/Suggestions";

function Match() {
  const { id } = useParams<{ id: string }>();
  return <MatchDetailView id={Number(id)} />;
}

/** Cache Components: reading the URL is request data, so it waits inside Suspense. */
export default function MatchPage() {
  return (
    <Suspense>
      <AppShell>
        <Match />
      </AppShell>
    </Suspense>
  );
}
