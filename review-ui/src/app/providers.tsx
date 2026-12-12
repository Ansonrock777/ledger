"use client";

import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { ThemeProvider, useTheme } from "next-themes";
import { useState, type ReactNode } from "react";
import { Toaster } from "sonner";
import { UnauthorizedError } from "@/api/client";
import { AuthProvider } from "@/lib/auth";
import { ShortcutsProvider } from "@/lib/shortcuts";

export function Providers({ children }: { children: ReactNode }) {
  // One client per browser tab; data is re-fetched after every action (M8.3).
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          // One retry for a network blip; never for 401 (same credentials, same answer).
          queries: { retry: (count, error) => !(error instanceof UnauthorizedError) && count < 1, refetchOnWindowFocus: false },
        },
      }),
  );
  return (
    <ThemeProvider attribute="class" defaultTheme="system" enableSystem disableTransitionOnChange>
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <ShortcutsProvider>{children}</ShortcutsProvider>
          <ThemedToaster />
        </AuthProvider>
      </QueryClientProvider>
    </ThemeProvider>
  );
}

/** Toasts follow the light/dark choice instead of always being light. */
function ThemedToaster() {
  const { resolvedTheme } = useTheme();
  return <Toaster position="bottom-right" closeButton theme={resolvedTheme === "dark" ? "dark" : "light"} />;
}
