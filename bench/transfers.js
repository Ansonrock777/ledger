// M9.1 benchmark (BUILD-PROMPT 9.1, M9.1): 50 virtual users for 60 s against the throwaway stack
// (scripts/review-stack.ps1). Two scenarios, run one at a time with SCENARIO=spread or hot:
//   spread: customer transfers between N accounts (locks spread over many rows)
//   hot:    staff deposits into random accounts; every one locks the single OUTSIDE row
//   auth:   GET /me only: the cost of an HTTP Basic login (BCrypt) with no ledger work
// Passwords are the throwaway stack's TEST values, not secrets.
import http from "k6/http";
import encoding from "k6/encoding";
import { check } from "k6";

const BASE = __ENV.BASE_URL || "http://host.docker.internal:8080";
const SCENARIO = __ENV.SCENARIO || "spread";
const ACCOUNTS = Number(__ENV.ACCOUNTS || 20);
const USER_PW = __ENV.USER_PASSWORD || "e2e-user-pw";
const STAFF_PW = __ENV.STAFF_PASSWORD || "e2e-staff-pw";

export const options = {
  vus: 50,
  duration: "60s",
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

function basic(user, password) {
  return { Authorization: "Basic " + encoding.b64encode(`${user}:${password}`), "Content-Type": "application/json" };
}

function post(path, body, headers, key) {
  return http.post(`${BASE}${path}`, JSON.stringify(body), {
    headers: Object.assign({ "Idempotency-Key": key }, headers),
    tags: { name: path },
  });
}

// Opens ACCOUNTS accounts (half for asha, half for ravi) and funds each with ₹10 lakh.
export function setup() {
  const owners = [
    { user: "asha", headers: basic("asha", USER_PW) },
    { user: "ravi", headers: basic("ravi", USER_PW) },
  ];
  const staff = basic("staff", STAFF_PW);
  const run = Date.now();
  const accounts = [];
  for (let i = 0; i < ACCOUNTS; i++) {
    const owner = owners[i % 2];
    const res = http.post(`${BASE}/accounts`, "{}", { headers: owner.headers });
    if (res.status !== 201) throw new Error(`open account failed: ${res.status} ${res.body}`);
    const id = res.json("id");
    const dep = post("/deposits", { accountId: id, amountPaise: 100_000_000, bankReference: `BENCH-FLOAT-${run}-${i}` }, staff, `bench-float-${run}-${i}`);
    if (dep.status !== 201) throw new Error(`float deposit failed: ${dep.status} ${dep.body}`);
    accounts.push({ id, user: owner.user });
  }
  return { accounts, run };
}

export default function (data) {
  const { accounts, run } = data;
  const key = `bench-${SCENARIO}-${run}-${__VU}-${__ITER}`;
  if (SCENARIO === "auth") {
    // Baseline: one HTTP Basic login (BCrypt check) and no ledger write. The ceiling for any call.
    const res = http.get(`${BASE}/me`, { headers: basic("asha", USER_PW), tags: { name: "/me" } });
    check(res, { "me 200": (r) => r.status === 200 });
  } else if (SCENARIO === "hot") {
    const to = accounts[Math.floor(Math.random() * accounts.length)];
    const res = post("/deposits", { accountId: to.id, amountPaise: 100, bankReference: `BENCH-${key}` }, basic("staff", STAFF_PW), key);
    check(res, { "deposit 201": (r) => r.status === 201 });
    if (res.status !== 201) console.warn(`deposit ${res.status} ${res.error || ""} ${String(res.body).slice(0, 200)}`);
  } else {
    const i = Math.floor(Math.random() * accounts.length);
    let j = Math.floor(Math.random() * (accounts.length - 1));
    if (j >= i) j++;
    const from = accounts[i];
    const res = post("/transfers", { fromAccountId: from.id, toAccountId: accounts[j].id, amountPaise: 100 }, basic(from.user, USER_PW), key);
    check(res, { "transfer 201": (r) => r.status === 201 });
    if (res.status !== 201) console.warn(`transfer ${res.status} ${res.error || ""} ${String(res.body).slice(0, 200)}`);
  }
}

export function handleSummary(data) {
  return {
    [`/bench/results/${SCENARIO}.json`]: JSON.stringify(data, null, 2),
    stdout: `\n${SCENARIO}: ${data.metrics.iterations.values.rate.toFixed(1)} req/s, ` +
      `p95 ${data.metrics.http_req_duration.values["p(95)"].toFixed(1)} ms, ` +
      `failed ${(data.metrics.http_req_failed.values.rate * 100).toFixed(2)}%\n`,
  };
}
