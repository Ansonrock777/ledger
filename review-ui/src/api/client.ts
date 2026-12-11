import createClient, { type Middleware } from "openapi-fetch";
import type { paths } from "./schema";

/** Where the Ledger API runs. Override with NEXT_PUBLIC_API_URL at build time. */
export const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

/**
 * The HTTP Basic header for the signed-in staff member. Kept in this module's memory only: never
 * localStorage, sessionStorage or a cookie, so a reload signs the user out (design brief, 8.1).
 */
let authorization: string | null = null;

export function setCredentials(username: string, password: string) {
  // btoa handles Latin-1 only; encode as UTF-8 bytes first so any password works.
  const bytes = new TextEncoder().encode(`${username}:${password}`);
  authorization = "Basic " + btoa(String.fromCharCode(...bytes));
}

export function clearCredentials() {
  authorization = null;
}

/** Called once when the API rejects the stored credentials (set by AuthProvider). */
let onSessionEnded: () => void = () => {};

export function whenSessionEnds(listener: () => void) {
  onSessionEnded = listener;
}

const auth: Middleware = {
  onRequest({ request }) {
    if (authorization) {
      request.headers.set("Authorization", authorization);
    }
    return request;
  },
  onResponse({ response }) {
    // Signed in, but the API no longer accepts us (password changed, user removed): sign out
    // instead of showing a "try again" that can never work.
    if (response.status === 401 && authorization) {
      clearCredentials();
      onSessionEnded();
    }
    return response;
  },
};

/** Thrown for 401 so queries are not retried with the same rejected credentials. */
export class UnauthorizedError extends Error {}

/** Typed client: paths, parameters and bodies come from openapi.json (npm run gen:api). */
export const api = createClient<paths>({ baseUrl: API_URL });
api.use(auth);

/** An RFC 9457 problem from the API, or a network failure, as one readable message. */
export function problemMessage(error: unknown, fallback = "The request failed. Try again."): string {
  if (error && typeof error === "object") {
    const p = error as { detail?: unknown; title?: unknown; errors?: unknown };
    if (Array.isArray(p.errors) && p.errors.length > 0) return p.errors.join("\n");
    if (p.errors && typeof p.errors === "object") return Object.values(p.errors).join("\n");
    if (typeof p.detail === "string") return p.detail;
    if (typeof p.title === "string") return p.title;
  }
  return fallback;
}
