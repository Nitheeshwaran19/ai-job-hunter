"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { API_BASE_URL, apiFetch } from "../lib/api";

interface DashboardMetrics {
  totalDiscovered: number;
  newJobs: number;
  strongMatches: number;
  applicationsCount: number;
  needsInputCount: number;
  interviewsCount: number;
  offersCount: number;
}

export default function HomePage() {
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const loadOverview = useCallback(async () => {
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/dashboard`, {
        cache: "no-store",
      });
      const data = await response.json();
      if (!response.ok) {
        throw new Error(data.message ?? "Could not load your search overview.");
      }
      setMetrics(data as DashboardMetrics);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not load your search overview.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadOverview();
  }, [loadOverview]);

  const stats = metrics
    ? [
        { label: "New jobs", value: metrics.newJobs, href: "/jobs" },
        { label: "Strong matches", value: metrics.strongMatches, href: "/jobs" },
        { label: "Applications", value: metrics.applicationsCount, href: "/applications" },
        { label: "Interviews", value: metrics.interviewsCount, href: "/applications" },
      ]
    : [];

  return (
    <main className="mx-auto max-w-7xl space-y-8 px-5 py-10 sm:px-8">
      <section className="rounded-2xl border border-slate-800 bg-slate-900 p-7 sm:p-10">
        <p className="text-xs font-semibold uppercase tracking-[0.16em] text-sky-300">Your job search</p>
        <div className="mt-4 flex flex-col gap-6 md:flex-row md:items-end md:justify-between">
          <div className="max-w-2xl">
            <h1 className="text-3xl font-semibold tracking-tight text-white sm:text-4xl">A clearer path to your next role.</h1>
            <p className="mt-4 text-base leading-7 text-slate-300">Find relevant openings, understand how they match your experience, and keep applications and follow-ups organized.</p>
          </div>
          <Link href="/jobs" className="inline-flex w-fit items-center rounded-lg bg-sky-400 px-5 py-3 text-sm font-semibold text-slate-950 transition hover:bg-sky-300">
            Browse jobs <span className="ml-2" aria-hidden="true">→</span>
          </Link>
        </div>
        <p className="mt-6 border-t border-slate-800 pt-4 text-xs leading-5 text-slate-400">You review and submit applications yourself. The workspace does not guess application answers or bypass employer-site protections.</p>
      </section>

      <section aria-labelledby="search-progress" className="space-y-4">
        <div className="flex items-end justify-between gap-4">
          <div>
            <h2 id="search-progress" className="text-lg font-semibold text-white">Search progress</h2>
            <p className="mt-1 text-sm text-slate-400">A quick view of your current pipeline.</p>
          </div>
          <Link href="/dashboard" className="text-sm font-medium text-sky-300 hover:text-sky-200">Full dashboard →</Link>
        </div>
        {error ? (
          <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-900/70 bg-rose-950/40 p-4 text-sm text-rose-200">
            <span>{error}</span>
            <button type="button" onClick={() => { setLoading(true); setError(null); void loadOverview(); }} disabled={loading} className="rounded-md border border-rose-800 px-3 py-2 font-medium hover:bg-rose-900/40 disabled:opacity-50">Try again</button>
          </div>
        ) : loading ? (
          <p className="text-sm text-slate-400" role="status">Loading your search progress…</p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {stats.map((stat) => (
              <Link key={stat.label} href={stat.href} className="rounded-xl border border-slate-800 bg-slate-900 p-5 transition hover:border-slate-700 hover:bg-slate-900/80">
                <span className="text-sm text-slate-400">{stat.label}</span>
                <span className="mt-3 block text-3xl font-semibold tabular-nums text-white">{stat.value}</span>
              </Link>
            ))}
          </div>
        )}
      </section>

      <section aria-labelledby="workflow-title" className="space-y-4">
        <div>
          <h2 id="workflow-title" className="text-lg font-semibold text-white">A practical workflow</h2>
          <p className="mt-1 text-sm text-slate-400">Keep the important steps in one place.</p>
        </div>
        <div className="grid gap-3 md:grid-cols-3">
          {[
            { step: "01", title: "Review your profile", detail: "Check extracted resume details and correct your preferences.", href: "/resume", action: "Review resume" },
            { step: "02", title: "Find suitable roles", detail: "Discover postings and compare transparent match signals.", href: "/jobs", action: "Explore jobs" },
            { step: "03", title: "Prepare and follow up", detail: "Review application drafts and keep your progress current.", href: "/applications", action: "Open applications" },
          ].map((item) => (
            <article key={item.step} className="rounded-xl border border-slate-800 bg-slate-900/70 p-5">
              <p className="text-xs font-medium tracking-wide text-slate-500">{item.step} · WORKFLOW</p>
              <h3 className="mt-3 text-base font-semibold text-white">{item.title}</h3>
              <p className="mt-2 min-h-12 text-sm leading-6 text-slate-400">{item.detail}</p>
              <Link href={item.href} className="mt-4 inline-block text-sm font-medium text-sky-300 hover:text-sky-200">{item.action} →</Link>
            </article>
          ))}
        </div>
      </section>
    </main>
  );
}
