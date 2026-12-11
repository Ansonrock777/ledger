"use client";

import { useParams } from "next/navigation";
import { Suspense } from "react";
import { AppShell } from "@/components/AppShell";
import { BreakDetailView } from "@/components/BreakDetailView";

function Break() {
  const { id } = useParams<{ id: string }>();
  return <BreakDetailView id={Number(id)} />;
}

/** Cache Components: reading the URL is request data, so it waits inside Suspense. */
export default function BreakPage() {
  return (
    <Suspense>
      <AppShell>
        <Break />
      </AppShell>
    </Suspense>
  );
}
