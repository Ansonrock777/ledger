"use client";

import { AppShell } from "@/components/AppShell";
import { SuggestionsList } from "@/components/Suggestions";

export default function SuggestionsPage() {
  return (
    <AppShell>
      <SuggestionsList />
    </AppShell>
  );
}
