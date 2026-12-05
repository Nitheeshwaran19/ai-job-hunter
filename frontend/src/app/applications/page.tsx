"use client";

import Link from "next/link";
import { useCallback, useEffect, useMemo, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";
const filters = ["ALL", "NEEDS_USER_INPUT", "READY_TO_APPLY", "MANUAL_REQUIRED", "APPLIED", "INTERVIEW", "REJECTED", "OFFER"];
const nextStatuses: Record<string, string[]> = {
  TAILORED: ["NEEDS_USER_INPUT", "READY_TO_APPLY", "MANUAL_REQUIRED"],
  NEEDS_USER_INPUT: ["READY_TO_APPLY", "MANUAL_REQUIRED"],
  READY_TO_APPLY: ["APPLIED", "MANUAL_REQUIRED"],
  MANUAL_REQUIRED: ["APPLIED"],
  APPLIED: ["INTERVIEW", "REJECTED", "OFFER"],
  INTERVIEW: ["REJECTED", "OFFER"],
};

interface ApplicationSummary {
  id: number;
  jobTitle: string;
  company: string;
  applyUrl: string;
  status: string;
  missingAnswersJson: string | null;
  updatedAt: string;
}

export default function ApplicationsPage() {
  const [items, setItems] = useState<ApplicationSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [filter, setFilter] = useState("ALL");
  const [error, setError] = useState<string | null>(null);
  const [updatingId, setUpdatingId] = useState<number | null>(null);

  const loadApplications = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/applications`, { cache: "no-store" });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not load applications.");
      setItems(Array.isArray(data) ? data : []);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not load applications.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void loadApplications(); }, [loadApplications]);

  const visibleItems = useMemo(
    () => filter === "ALL" ? items : items.filter((item) => item.status === filter),
    [filter, items],
  );

  async function updateStatus(application: ApplicationSummary, status: string) {
    setUpdatingId(application.id);
    setError(null);
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/applications/${application.id}/status`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ status, details: `Marked ${status.replaceAll("_", " ").toLowerCase()} by user in the tracker.` }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not update application status.");
      await loadApplications();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not update application status.");
    } finally {
      setUpdatingId(null);
    }
  }

  return (
    <main className="mx-auto max-w-6xl space-y-6 px-5 py-10 sm:px-8">
      <header>
        <p className="text-xs font-semibold uppercase tracking-wider text-sky-400">Step 6 · Application tracker</p>
        <h1 className="mt-1 text-3xl font-bold text-white">Applications <span className="text-slate-400">({items.length})</span></h1>
        <p className="mt-2 text-sm text-slate-400">Track real-world progress. Status changes are recorded in the audit history; they do not submit applications.</p>
      </header>
      {error && <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{error}</p>}
      <div className="flex gap-2 overflow-x-auto pb-1" role="tablist" aria-label="Filter applications by status">
        {filters.map((status) => {
          const count = status === "ALL" ? items.length : items.filter((item) => item.status === status).length;
          return <button key={status} role="tab" aria-selected={filter === status} onClick={() => setFilter(status)} className={`whitespace-nowrap rounded-full border px-3 py-1.5 text-xs font-semibold transition ${filter === status ? "border-sky-400/40 bg-sky-400/15 text-sky-200" : "border-slate-800 bg-slate-900 text-slate-400 hover:text-white"}`}>{status === "ALL" ? "All" : status.replaceAll("_", " ")} <span className="ml-1 opacity-70">{count}</span></button>;
        })}
      </div>
      {loading ? <p className="text-sm text-slate-400">Loading applications…</p> : visibleItems.length === 0 ? (
        <section className="rounded-2xl border border-slate-800 bg-slate-900 p-7">
          <h2 className="text-lg font-semibold text-white">{items.length ? "No applications in this stage" : "Your tracker is ready"}</h2>
          <p className="mt-2 text-sm text-slate-400">{items.length ? "Choose another status filter to see the rest of your pipeline." : "Prepare an application package from a job to start tracking it."}</p>
          {!items.length && <Link href="/jobs" className="mt-4 inline-flex rounded-lg bg-sky-400 px-4 py-2 text-sm font-bold text-slate-950">Browse jobs</Link>}
        </section>
      ) : (
        <div className="space-y-3">
          {visibleItems.map((application) => {
            const options = nextStatuses[application.status] ?? [];
            return (
              <article key={application.id} className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5">
                <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <Link href={`/applications/${application.id}`} className="text-lg font-semibold text-white hover:text-sky-300">{application.jobTitle}</Link>
                      <span className="rounded-full bg-sky-500/10 px-2.5 py-1 text-xs font-semibold text-sky-200">{application.status.replaceAll("_", " ")}</span>
                    </div>
                    <p className="mt-1 text-sm text-slate-400">{application.company} · Updated {new Date(application.updatedAt).toLocaleDateString()}</p>
                    {application.missingAnswersJson && <p className="mt-2 text-xs text-amber-300">Profile information to complete: {application.missingAnswersJson}</p>}
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Link href={`/applications/${application.id}`} className="rounded-lg border border-slate-700 px-3 py-2 text-xs font-semibold text-slate-200 hover:bg-slate-800">View details</Link>
                    {options.length > 0 && <label className="flex items-center gap-2 text-xs text-slate-400"><span className="sr-only">Update status for {application.jobTitle}</span><select value="" disabled={updatingId === application.id} onChange={(event) => { if (event.target.value) void updateStatus(application, event.target.value); }} className="rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white"><option value="">Update status…</option>{options.map((status) => <option key={status} value={status}>{status.replaceAll("_", " ")}</option>)}</select></label>}
                    <a href={application.applyUrl} target="_blank" rel="noreferrer" className="rounded-lg bg-sky-400 px-3 py-2 text-xs font-bold text-slate-950 hover:bg-sky-300">Open posting</a>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </main>
  );
}
