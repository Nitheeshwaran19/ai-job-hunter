"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { API_BASE_URL, apiFetch } from "../../lib/api";

interface JobItem {
  id: number;
  title: string;
  company: string;
  location: string;
  workMode: string;
  applyUrl: string;
  source: string;
  status: string;
  matchScore: number | null;
  matchedSkillsJson: string | null;
  missingSkillsJson: string | null;
  decision: string | null;
}

interface ImportForm {
  title: string;
  company: string;
  location: string;
  applyUrl: string;
  description: string;
  source: string;
}

interface SearchSuggestion {
  value: string;
  category: string;
}

const emptyImport: ImportForm = {
  title: "",
  company: "",
  location: "",
  applyUrl: "",
  description: "",
  source: "CUSTOM",
};

function parseSkills(value: string | null): string[] {
  if (!value) return [];
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
}

export default function JobsPage() {
  const [jobs, setJobs] = useState<JobItem[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [query, setQuery] = useState("");
  const [suggestions, setSuggestions] = useState<SearchSuggestion[]>([]);
  const [suggestionIndex, setSuggestionIndex] = useState(-1);
  const [suggestionError, setSuggestionError] = useState<string | null>(null);
  const suppressSuggestionsFor = useRef<string | null>(null);
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [discovering, setDiscovering] = useState(false);
  const [matching, setMatching] = useState(false);
  const [syncSummary, setSyncSummary] = useState<string | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const [importForm, setImportForm] = useState<ImportForm>(emptyImport);
  const [importing, setImporting] = useState(false);

  const loadJobs = useCallback(async (searchText: string, status = "ALL") => {
    try {
      const params = new URLSearchParams({ page: "0", size: "30" });
      if (searchText.trim()) params.set("q", searchText.trim());
      if (status !== "ALL") params.set("status", status);
      const response = await apiFetch(`${API_BASE_URL}/api/v1/jobs?${params}`, { cache: "no-store" });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not load jobs.");
      setJobs(Array.isArray(data.items) ? data.items : []);
      setTotalElements(typeof data.totalElements === "number" ? data.totalElements : 0);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not load jobs.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { void loadJobs("", statusFilter); }, [loadJobs, statusFilter]);

  useEffect(() => {
    const searchText = query.trim();
    if (suppressSuggestionsFor.current === searchText) {
      suppressSuggestionsFor.current = null;
      setSuggestions([]);
      setSuggestionIndex(-1);
      return;
    }
    suppressSuggestionsFor.current = null;
    if (searchText.length < 2) {
      setSuggestions([]);
      setSuggestionError(null);
      setSuggestionIndex(-1);
      return;
    }

    const controller = new AbortController();
    let active = true;
    const timer = window.setTimeout(async () => {
      try {
        const params = new URLSearchParams({ q: searchText });
        const response = await apiFetch(`${API_BASE_URL}/api/v1/jobs/suggestions?${params}`, {
          cache: "no-store",
          signal: controller.signal,
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data.message ?? "Could not load search suggestions.");
        if (active) {
          setSuggestions(Array.isArray(data) ? data : []);
          setSuggestionError(null);
          setSuggestionIndex(-1);
        }
      } catch (cause) {
        if (controller.signal.aborted) return;
        if (active) {
          setSuggestions([]);
          setSuggestionError(cause instanceof Error ? cause.message : "Could not load search suggestions.");
        }
      }
    }, 250);

    return () => {
      active = false;
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [query]);

  function chooseSuggestion(suggestion: SearchSuggestion) {
    suppressSuggestionsFor.current = suggestion.value.trim();
    setQuery(suggestion.value);
    setSuggestions([]);
    setSuggestionIndex(-1);
    setSuggestionError(null);
    setLoading(true);
    setError(null);
    void loadJobs(suggestion.value, statusFilter);
  }

  async function handleDiscover() {
    setDiscovering(true);
    setSyncSummary(null);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/jobs/discover`, { method: "POST" });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not discover jobs.");
      setSyncSummary(`Fetched ${data.fetchedCount ?? 0} real jobs, inserted ${data.insertedCount ?? 0} new, skipped ${data.duplicateSkippedCount ?? 0} duplicates.`);
      setLoading(true);
      await loadJobs(query, statusFilter);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not discover jobs.");
    } finally {
      setDiscovering(false);
    }
  }

  async function handleRunMatching() {
    setMatching(true);
    setSyncSummary(null);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/matching/run?limit=100`, { method: "POST" });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not run matching.");
      setSyncSummary(`Matched ${data.evaluatedCount ?? 0} jobs (Ollama reviewed: ${data.aiEvaluatedCount ?? 0}; AI status: ${data.aiMatchStatus ?? "NOT_USED"}; Stage 1 skipped: ${data.skippedStage1Count ?? 0}) -> Auto: ${data.autoApplyCandidates ?? 0}, Review: ${data.reviewCandidates ?? 0}, Needs input: ${data.needsInputCandidates ?? 0}.`);
      setLoading(true);
      await loadJobs(query, statusFilter);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not run matching.");
    } finally {
      setMatching(false);
    }
  }

  async function handleImport(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setImporting(true);
    setError(null);
    setSyncSummary(null);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/jobs/import`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(importForm),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not import this job.");
      setSyncSummary(data.message ?? (data.alreadyExists ? "Job already exists." : "Job imported."));
      setImportOpen(false);
      setImportForm(emptyImport);
      setLoading(true);
      await loadJobs(query, statusFilter);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not import this job.");
    } finally {
      setImporting(false);
    }
  }

  return (
    <main className="mx-auto max-w-5xl px-6 py-10 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-sky-300">Job search</p>
          <h1 className="mt-1 text-3xl font-semibold tracking-tight text-white">Job opportunities <span className="text-slate-500">({totalElements})</span></h1>
          <p className="mt-2 text-sm text-slate-400">Explore current postings, compare match signals, and prepare applications for your review.</p>
        </div>
        <div className="flex items-center gap-3">
          <button type="button" onClick={() => setImportOpen(true)} className="rounded-lg border border-slate-700 bg-slate-900 px-4 py-2 text-sm font-semibold text-slate-200 hover:bg-slate-800">
            Quick import
          </button>
          <button type="button" onClick={handleRunMatching} disabled={matching} className="rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-4 py-2 text-sm font-semibold text-emerald-200 hover:bg-emerald-500/25 disabled:opacity-50">
            {matching ? "Matching..." : "Run Matching"}
          </button>
          <button type="button" onClick={handleDiscover} disabled={discovering} className="rounded-lg bg-sky-500 px-4 py-2 text-sm font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50">
            {discovering ? "Finding jobs…" : "Find new jobs"}
          </button>
        </div>
      </div>
      {syncSummary && <div className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-200">{syncSummary}</div>}
      <form onSubmit={(event) => { event.preventDefault(); suppressSuggestionsFor.current = query.trim(); setSuggestions([]); setSuggestionIndex(-1); setLoading(true); setError(null); void loadJobs(query, statusFilter); }} className="flex gap-3">
        <div className="relative flex-1">
          <input
            type="search"
            value={query}
            maxLength={100}
            role="combobox"
            aria-autocomplete="list"
            aria-expanded={suggestions.length > 0}
            aria-controls="job-search-suggestions"
            aria-activedescendant={suggestionIndex >= 0 ? `job-search-suggestion-${suggestionIndex}` : undefined}
            onChange={(event) => setQuery(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Escape") {
                setSuggestions([]);
                setSuggestionIndex(-1);
              } else if (event.key === "ArrowDown" && suggestions.length > 0) {
                event.preventDefault();
                setSuggestionIndex((current) => (current + 1) % suggestions.length);
              } else if (event.key === "ArrowUp" && suggestions.length > 0) {
                event.preventDefault();
                setSuggestionIndex((current) => (current <= 0 ? suggestions.length - 1 : current - 1));
              } else if (event.key === "Enter" && suggestionIndex >= 0) {
                event.preventDefault();
                chooseSuggestion(suggestions[suggestionIndex]);
              }
            }}
            placeholder="Search jobs, companies, or locations"
            className="w-full rounded-lg border border-slate-800 bg-slate-900 px-4 py-2 text-sm text-white placeholder-slate-500"
          />
          {suggestions.length > 0 && (
            <div id="job-search-suggestions" role="listbox" className="absolute z-20 mt-1 max-h-72 w-full overflow-y-auto rounded-lg border border-slate-700 bg-slate-900 py-1 shadow-xl">
              {suggestions.map((suggestion, index) => (
                <button
                  key={`${suggestion.category}-${suggestion.value}`}
                  id={`job-search-suggestion-${index}`}
                  type="button"
                  role="option"
                  aria-selected={index === suggestionIndex}
                  onMouseDown={(event) => event.preventDefault()}
                  onClick={() => chooseSuggestion(suggestion)}
                  className={`flex w-full items-center justify-between gap-3 px-4 py-2 text-left text-sm ${index === suggestionIndex ? "bg-sky-500/15 text-sky-200" : "text-slate-200 hover:bg-slate-800"}`}
                >
                  <span className="truncate">{suggestion.value}</span>
                  <span className="shrink-0 text-xs capitalize text-slate-400">{suggestion.category}</span>
                </button>
              ))}
            </div>
          )}
          {suggestionError && <p className="mt-1 text-xs text-rose-300" role="status">{suggestionError}</p>}
        </div>
        <button type="submit" className="rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-sm font-medium text-white">Filter</button>
      </form>
      {error && <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{error}</p>}
      {importOpen && (
        <div className="fixed inset-0 z-50 grid place-items-center overflow-y-auto bg-slate-950/80 p-4 backdrop-blur-sm" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setImportOpen(false); }}>
          <section role="dialog" aria-modal="true" aria-labelledby="job-import-title" className="w-full max-w-xl rounded-2xl border border-slate-700 bg-slate-900 p-6 shadow-2xl">
            <div className="flex items-start justify-between gap-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wider text-sky-400">Manual import</p>
                <h2 id="job-import-title" className="mt-1 text-xl font-bold text-white">Add a job you found</h2>
                <p className="mt-2 text-sm leading-5 text-slate-400">Paste a public posting link from Naukri, LinkedIn, or a company career page. We only save the details you enter; no scraping or external-site access is performed.</p>
              </div>
              <button type="button" aria-label="Close import form" onClick={() => setImportOpen(false)} className="rounded-lg px-2 py-1 text-slate-400 hover:bg-slate-800 hover:text-white">✕</button>
            </div>
            <form onSubmit={handleImport} className="mt-5 space-y-4">
              <div className="grid gap-4 sm:grid-cols-2">
                <label className="text-xs text-slate-300">Job title<input required maxLength={255} value={importForm.title} onChange={(event) => setImportForm({ ...importForm, title: event.target.value })} className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white" /></label>
                <label className="text-xs text-slate-300">Company<input required maxLength={255} value={importForm.company} onChange={(event) => setImportForm({ ...importForm, company: event.target.value })} className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white" /></label>
                <label className="text-xs text-slate-300">Location<input maxLength={255} value={importForm.location} onChange={(event) => setImportForm({ ...importForm, location: event.target.value })} placeholder="Bengaluru, India / Remote" className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white" /></label>
                <label className="text-xs text-slate-300">Found on<select value={importForm.source} onChange={(event) => setImportForm({ ...importForm, source: event.target.value })} className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white"><option value="NAUKRI">Naukri</option><option value="LINKEDIN">LinkedIn</option><option value="CAREER_PAGE">Company career page</option><option value="CUSTOM">Other / custom</option></select></label>
              </div>
              <label className="block text-xs text-slate-300">Public job posting URL<input required type="url" maxLength={2048} value={importForm.applyUrl} onChange={(event) => setImportForm({ ...importForm, applyUrl: event.target.value })} placeholder="https://…" className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white" /></label>
              <label className="block text-xs text-slate-300">Description (optional)<textarea maxLength={100000} rows={4} value={importForm.description} onChange={(event) => setImportForm({ ...importForm, description: event.target.value })} className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-white" /></label>
              <div className="flex justify-end gap-3 pt-1">
                <button type="button" onClick={() => setImportOpen(false)} className="rounded-lg border border-slate-700 px-4 py-2 text-sm text-slate-300 hover:bg-slate-800">Cancel</button>
                <button type="submit" disabled={importing} className="rounded-lg bg-sky-400 px-4 py-2 text-sm font-bold text-slate-950 disabled:opacity-50">{importing ? "Adding…" : "Add to jobs"}</button>
              </div>
            </form>
          </section>
        </div>
      )}
      <div className="flex gap-2 overflow-x-auto pb-1" role="tablist" aria-label="Filter jobs by status">
        {["ALL", "DISCOVERED", "SHORTLISTED", "REVIEW", "NEEDS_USER_INPUT", "SKIPPED"].map((status) => (
          <button key={status} role="tab" aria-selected={statusFilter === status} onClick={() => { setLoading(true); setError(null); setStatusFilter(status); }} className={`whitespace-nowrap rounded-full border px-3 py-1.5 text-xs font-semibold transition ${statusFilter === status ? "border-sky-400/40 bg-sky-400/15 text-sky-200" : "border-slate-800 bg-slate-900 text-slate-400 hover:text-white"}`}>{status === "ALL" ? "All jobs" : status.replaceAll("_", " ")}</button>
        ))}
      </div>
      {loading ? (
        <p className="text-sm text-slate-400">Loading jobs...</p>
      ) : jobs.length === 0 ? (
        <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 text-sm text-slate-300">No jobs match this view. Try another filter or choose <strong>Find new jobs</strong> to refresh current postings.</div>
      ) : (
        <div className="grid grid-cols-1 gap-4">
          {jobs.map((job) => {
            const matched = parseSkills(job.matchedSkillsJson);
            const missing = parseSkills(job.missingSkillsJson);
            return (
            <div key={job.id} className="rounded-2xl border border-slate-800 bg-slate-900/80 p-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 transition hover:border-slate-700">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <Link href={`/jobs/${job.id}`} className="text-lg font-semibold text-white hover:text-sky-400">{job.title}</Link>
                  {job.source === "JOBICY" || job.source === "HIMALAYAS" ? (
                    <a
                      href={job.source === "JOBICY" ? "https://jobicy.com" : "https://himalayas.app"}
                      target="_blank"
                      rel="noreferrer"
                      className="rounded bg-slate-800 px-2 py-0.5 text-xs font-medium text-slate-300 underline decoration-slate-500 underline-offset-2"
                    >
                      {job.source === "JOBICY" ? "Jobicy source" : "Himalayas source"}
                    </a>
                  ) : (
                    <span className="rounded bg-slate-800 px-2 py-0.5 text-xs font-mono text-slate-300">{job.source}</span>
                  )}
                  <span className="rounded bg-sky-500/15 px-2 py-0.5 text-xs font-semibold text-sky-300">{job.status}</span>
                </div>
                <p className="text-sm text-slate-300">{job.company} &bull; {job.location} ({job.workMode})</p>
                {job.matchScore !== null && <p className="text-xs font-semibold text-emerald-300">Match Score: {job.matchScore}%</p>}
                {job.decision && <p className="text-xs font-semibold text-violet-300">Decision: {job.decision}</p>}
                {matched.length > 0 && <div className="flex flex-wrap gap-1.5 pt-1">{matched.map((skill) => <span key={skill} className="rounded-full bg-emerald-500/10 px-2.5 py-1 text-[11px] text-emerald-200">{skill}</span>)}</div>}
                {missing.length > 0 && <div className="flex flex-wrap gap-1.5 pt-1">{missing.map((skill) => <span key={skill} className="rounded-full bg-amber-500/10 px-2.5 py-1 text-[11px] text-amber-200">Gap: {skill}</span>)}</div>}
              </div>
              <div className="flex items-center gap-3">
                <Link href={`/jobs/${job.id}`} className="rounded-lg border border-slate-700 bg-slate-800 px-3 py-2 text-xs font-medium text-white hover:bg-slate-700">View Details</Link>
                <a href={job.applyUrl} target="_blank" rel="noreferrer" className="rounded-lg bg-sky-500 px-3 py-2 text-xs font-semibold text-slate-950 hover:bg-sky-400">Original Post</a>
              </div>
            </div>
            );
          })}
        </div>
      )}
    </main>
  );
}
