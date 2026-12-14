"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { UnauthorizedError, api, problemMessage } from "./client";
import type { components } from "./schema";

export type BreakView = components["schemas"]["BreakView"];
export type BreakDetail = components["schemas"]["BreakDetail"];
export type MatchView = components["schemas"]["MatchView"];
export type BankLineView = components["schemas"]["BankLineView"];
export type BookEntryView = components["schemas"]["BookEntryView"];

/** openapi-fetch returns { data, error }; turn an error into a thrown Error for TanStack Query. */
async function unwrap<T>(call: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const { data, error, response } = await call.catch(() => {
    throw new Error("Cannot reach the Ledger API. Check that it is running, then try again.");
  });
  if (error !== undefined || data === undefined) {
    if (response.status === 401) throw new UnauthorizedError("Your session ended. Sign in again.");
    throw new Error(problemMessage(error));
  }
  return data;
}

export function useBreaks(status: string | undefined, type: string | undefined) {
  return useQuery({
    queryKey: ["breaks", status ?? "ALL", type ?? "ALL"],
    queryFn: () => unwrap(api.GET("/breaks", { params: { query: { status, type } } })),
  });
}

export function useBreak(id: number) {
  return useQuery({
    queryKey: ["break", id],
    queryFn: () => unwrap(api.GET("/breaks/{id}", { params: { path: { id } } })),
  });
}

export function useSuggestions() {
  return useQuery({
    queryKey: ["matches", "SUGGESTED"],
    queryFn: () => unwrap(api.GET("/matches", { params: { query: { status: "SUGGESTED" } } })),
  });
}

export function useMatch(id: number) {
  return useQuery({
    queryKey: ["match", id],
    queryFn: () => unwrap(api.GET("/matches/{id}", { params: { path: { id } } })),
  });
}

/** After any decision, everything that lists breaks or matches is fetched again. */
function useInvalidateReview() {
  const client = useQueryClient();
  return () =>
    Promise.all(
      ["breaks", "break", "matches", "match"].map((key) => client.invalidateQueries({ queryKey: [key] })),
    );
}

export function useExplainBreak(id: number) {
  const invalidate = useInvalidateReview();
  return useMutation({
    mutationFn: (note: string) =>
      unwrap(api.POST("/breaks/{id}/explain", { params: { path: { id } }, body: { note } })),
    // Also after a failure: "already decided" means this screen is out of date.
    onSettled: invalidate,
  });
}

export function useDecideMatch(id: number) {
  const invalidate = useInvalidateReview();
  return useMutation({
    mutationFn: (decision: "confirm" | "reject") =>
      unwrap(
        decision === "confirm"
          ? api.POST("/matches/{id}/confirm", { params: { path: { id } } })
          : api.POST("/matches/{id}/reject", { params: { path: { id } } }),
      ),
    // Also after a failure: "already decided" means this screen is out of date.
    onSettled: invalidate,
  });
}
