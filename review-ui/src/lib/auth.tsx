"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { api, clearCredentials, setCredentials, whenSessionEnds } from "@/api/client";
import type { components } from "@/api/schema";

export type Me = components["schemas"]["Me"];

type Auth = {
  me: Me | null;
  /** Returns an error message, or null when signed in. */
  signIn: (username: string, password: string) => Promise<string | null>;
  signOut: () => void;
};

const AuthContext = createContext<Auth | null>(null);

/** Who is signed in. Lives in React state only: a reload signs out (credentials never stored). */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  const queryClient = useQueryClient();

  const signOut = useCallback(() => {
    clearCredentials();
    setMe(null);
    queryClient.clear(); // the next person to sign in must not see cached data
  }, [queryClient]);

  // A 401 on any call ends the session (see api/client.ts).
  useEffect(() => whenSessionEnds(signOut), [signOut]);

  const signIn = useCallback(async (username: string, password: string) => {
    setCredentials(username, password);
    try {
      const { data, response } = await api.GET("/me");
      if (response.status === 401) {
        clearCredentials();
        return "Wrong username or password.";
      }
      if (!data) {
        clearCredentials();
        return `Sign-in failed (HTTP ${response.status}). Try again.`;
      }
      if (data.role !== "STAFF") {
        clearCredentials();
        return "This console is for staff accounts.";
      }
      setMe(data);
      return null;
    } catch {
      clearCredentials();
      return "Cannot reach the Ledger API. Check that it is running.";
    }
  }, []);

  const value = useMemo(() => ({ me, signIn, signOut }), [me, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error("useAuth must be used inside AuthProvider");
  return auth;
}
