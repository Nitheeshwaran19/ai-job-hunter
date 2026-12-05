"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

interface HealthResponse {
  status: string;
  backend: string;
  database: string;
  timestamp: string;
  error?: string;
}

const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

const workflow = [
  { step: "01", title: "Build your profile", detail: "Upload a master resume and review extracted details.", href: "/resume", action: "Review resume" },
  { step: "02", title: "Find relevant roles", detail: "Discover live postings and run transparent matching.", href: "/jobs", action: "Explore jobs" },
  { step: "03", title: "Prepare and track", detail: "Tailor materials truthfully and update your own application tracker.", href: "/applications", action: "View pipeline" },
];

export default function HomePage() {
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [networkError, setNetworkError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const fetchHealth = useCallback(async () => {
    setLoading(true);
    setNetworkError(null);
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/health`, { cache: "no-store" });
      const data = (await response.json()) as HealthResponse;
      setHealth(data);
      if (!response.ok) setNetworkError(data.error ?? `Health check returned HTTP ${response.status}`);
    } catch (error) {
      setHealth(null);
      setNetworkError(error instanceof Error ? error.message : "Failed to reach backend API");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void fetchHealth(); }, [fetchHealth]);
  const allUp = health?.status === "UP" && health.backend === "UP" && health.database === "UP";

  return (
    <main className="mx-auto max-w-7xl space-y-8 px-5 py-10 sm:px-8">
      <section className="overflow-hidden rounded-3xl border border-slate-800 bg-gradient-to-br from-slate-900 via-slate-900 to-sky-950/60 p-7 shadow-2xl sm:p-10">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-sky-300">A focused job-search workspace</p>
        <div className="mt-4 flex flex-col gap-6 md:flex-row md:items-end md:justify-between">
          <div className="max-w-2xl">
            <h1 className="text-3xl font-bold tracking-tight text-white sm:text-5xl">Make your next move with clarity.</h1>
            <p className="mt-4 text-base leading-7 text-slate-300">Discover real openings, understand why they match, prepare truthful application materials, and keep every follow-up in one place.</p>
          </div>
          <Link href="/jobs" className="inline-flex w-fit items-center rounded-xl bg-sky-400 px-5 py-3 text-sm font-bold text-slate-950 transition hover:bg-sky-300">Explore jobs <span className="ml-2" aria-hidden="true">→</span></Link>
        </div>
        <p className="mt-6 border-t border-slate-700/70 pt-4 text-xs leading-5 text-slate-400">Applications are prepared for your review. This tool does not submit applications automatically or bypass external-site protections.</p>
      </section>

      <section className="grid gap-4 md:grid-cols-3">
        {workflow.map((item) => (
          <article key={item.step} className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 transition hover:border-slate-700">
            <p className="font-mono text-xs font-bold text-sky-400">{item.step} / WORKFLOW</p>
            <h2 className="mt-3 text-lg font-semibold text-white">{item.title}</h2>
            <p className="mt-2 min-h-12 text-sm leading-6 text-slate-400">{item.detail}</p>
            <Link href={item.href} className="mt-4 inline-block text-sm font-semibold text-sky-300 hover:text-sky-200">{item.action} →</Link>
          </article>
        ))}
      </section>

      <section className="rounded-2xl border border-slate-800 bg-slate-900/70 p-5 sm:p-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">System status</p>
            <h2 className="mt-1 text-lg font-semibold text-white">Application services</h2>
          </div>
          <div className={`rounded-full border px-3 py-1 text-xs font-bold ${allUp ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-300" : "border-amber-500/30 bg-amber-500/10 text-amber-200"}`}>
            {loading ? "CHECKING" : allUp ? "CONNECTED" : "ACTION REQUIRED"}
          </div>
        </div>
        {networkError && <p role="alert" className="mt-4 text-sm text-rose-300">{networkError}</p>}
        {health && (
          <dl className="mt-5 grid gap-3 sm:grid-cols-3">
            {[
              ["Backend", health.backend],
              ["Database", health.database],
              ["Last check", new Date(health.timestamp).toLocaleString()],
            ].map(([label, value]) => (
              <div key={label} className="rounded-xl border border-slate-800 bg-slate-950/70 p-4">
                <dt className="text-xs text-slate-500">{label}</dt>
                <dd className="mt-1 truncate text-sm font-semibold text-slate-200">{value}</dd>
              </div>
            ))}
          </dl>
        )}
        <button type="button" onClick={() => void fetchHealth()} disabled={loading} className="mt-4 text-xs font-semibold text-sky-300 hover:text-sky-200 disabled:opacity-50">
          {loading ? "Checking…" : "Recheck services"}
        </button>
      </section>
    </main>
  );
}
