import { useEffect } from "react";

/**
 * Sets the browser tab title. A rendered <title> is not enough here: Next re-inserts the layout's
 * metadata title after navigating and the first <title> wins, so put ours back whenever <head>
 * changes. The layout title stays as the fallback before the page is interactive.
 */
export function useTitle(title: string) {
  useEffect(() => {
    const full = `${title} · Ledger reconciliation`;
    const apply = () => {
      if (document.title !== full) document.title = full;
    };
    apply();
    const observer = new MutationObserver(apply);
    observer.observe(document.head, { childList: true, subtree: true, characterData: true });
    return () => observer.disconnect();
  }, [title]);
}
