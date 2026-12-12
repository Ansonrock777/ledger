"use client";

import { createContext, useContext, useMemo, useState, type ReactNode } from "react";

type Shortcuts = { enabled: boolean; setEnabled: (on: boolean) => void };

const ShortcutsContext = createContext<Shortcuts>({ enabled: true, setEnabled: () => {} });

/**
 * Single-key shortcuts (j, k, e) can be switched off: WCAG 2.2 SC 2.1.4, so speech-input users
 * do not trigger them by accident. On by default for the staff who clear breaks all day.
 */
export function ShortcutsProvider({ children }: { children: ReactNode }) {
  const [enabled, setEnabled] = useState(true);
  const value = useMemo(() => ({ enabled, setEnabled }), [enabled]);
  return <ShortcutsContext.Provider value={value}>{children}</ShortcutsContext.Provider>;
}

export function useShortcuts(): Shortcuts {
  return useContext(ShortcutsContext);
}
