"use client";

import { useEffect, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface DashboardMetrics {
  totalDiscovered: number;
  newJobs: number;
  strongMatches: number;
  applicationsCount: number;
  needsInputCount: number;
  interviewsCount: number;
  rejectedCount: number;
  offersCount: number;
}

export default function DashboardPage() {
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch(`${API_BASE_URL}/api/v1/dashboard`, { cache: "no-store" })
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.message ?? "Could not load dashboard metrics.");
        setMetrics(data as DashboardMetrics);
      })
      .catch((cause: unknown) => setError(cause instanceof Error ? cause.message : "Could not load dashboard metrics."));
  }, []);

  const cards = metrics ? [
    ["Total Discovered", metrics.totalDiscovered],
    ["New Jobs", metrics.newJobs],
    ["Strong Matches (>=80%)", metrics.strongMatches],
    ["Applications", metrics.applicationsCount],
    ["Needs Input", metrics.needsInputCount],
    ["Interviews", metrics.interviewsCount],
    ["Rejected", metrics.rejectedCount],
    ["Offers", metrics.offersCount],
  ] : [];

  return (
    <main className="mx-auto max-w-5xl px-6 py-10 space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-sky-400">Step 7 - Pipeline Overview</p>
          <h1 className="mt-1 text-3xl font-bold text-white">Job Hunter Dashboard</h1>
          <p className="mt-2 text-sm text-slate-400">A live snapshot of your discovery and application pipeline.</p>
        </div>
      </div>
      {error ? (
        <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{error}</p>
      ) : !metrics ? (
        <p className="text-sm text-slate-400">Loading dashboard metrics...</p>
      ) : (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-4">
          {cards.map(([label, value]) => (
            <div key={String(label)} className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5">
              <div className="text-xs text-slate-400">{label}</div><div className="mt-2 font-mono text-2xl font-bold text-white">{value}</div>
            </div>
          ))}
        </div>
      )}
    </main>
  );
}
