"use client";

import { useEffect, useMemo, useState } from "react";
import { API_BASE_URL, apiFetch } from "../../lib/api";

interface ResumeAnalysis {
  overallScore?: number;
  atsSuggestions?: string[];
  missingMeasurableImpactCount?: number;
  missingRelevantKeywords?: string[];
  improvementPoints?: string[];
  aiSuggestions?: string[];
  aiProvider?: string;
  aiStatus?: string;
  aiMessage?: string;
}

interface UploadResult {
  resumeId?: number;
  fileName?: string;
  extractedTextPreview?: string;
  profile?: {
    headline?: string;
    summary?: string;
    yearsOfExperience?: number | null;
    skills?: string[];
    preferredRoles?: string[];
    locations?: string[];
  };
  analysis?: ResumeAnalysis;
  message?: string;
  error?: string;
}

export default function ResumePage() {
  const [file, setFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [refreshingReview, setRefreshingReview] = useState(false);
  const [loadingSavedResume, setLoadingSavedResume] = useState(true);
  const [result, setResult] = useState<UploadResult | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    apiFetch(`${API_BASE_URL}/api/v1/resumes/master`, { cache: "no-store" })
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.message ?? `Could not load resume (HTTP ${response.status}).`);
        if (data?.id) {
          setResult({
            resumeId: data.id,
            fileName: data.fileName,
            extractedTextPreview: typeof data.rawText === "string" ? data.rawText.slice(0, 500) : "",
            profile: data.profile && typeof data.profile === "object" ? data.profile : undefined,
            analysis: typeof data.analysisJson === "string" && data.analysisJson
              ? JSON.parse(data.analysisJson) as ResumeAnalysis
              : undefined,
          });
        }
      })
      .catch((error: unknown) => setErrorMsg(error instanceof Error ? error.message : "Could not load saved resume."))
      .finally(() => setLoadingSavedResume(false));
  }, []);

  const recommendations = useMemo(() => {
    const analysis = result?.analysis;
    return [...new Set([
      ...(analysis?.atsSuggestions ?? []),
      ...(analysis?.improvementPoints ?? []),
      ...(analysis?.aiSuggestions ?? []),
    ])];
  }, [result]);

  async function handleUpload(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file) {
      setErrorMsg("Choose a PDF or DOCX resume before continuing.");
      return;
    }
    setUploading(true);
    setErrorMsg(null);
    try {
      const formData = new FormData();
      formData.append("file", file);
      const response = await apiFetch(`${API_BASE_URL}/api/v1/resumes/upload`, { method: "POST", body: formData });
      const data = (await response.json()) as UploadResult;
      if (!response.ok) throw new Error(data.message ?? data.error ?? `Upload failed (HTTP ${response.status}).`);
      setResult(data);
      setFile(null);
    } catch (error) {
      setErrorMsg(error instanceof Error ? error.message : "Could not analyze the resume.");
    } finally {
      setUploading(false);
    }
  }

  async function handleRefreshReview() {
    setRefreshingReview(true);
    setErrorMsg(null);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/resumes/master/analyze`, { method: "POST" });
      const data = (await response.json()) as UploadResult;
      if (!response.ok) throw new Error(data.message ?? data.error ?? `Could not refresh resume review (HTTP ${response.status}).`);
      setResult(data);
    } catch (error) {
      setErrorMsg(error instanceof Error ? error.message : "Could not refresh resume review.");
    } finally {
      setRefreshingReview(false);
    }
  }

  const score = result?.analysis?.overallScore;

  return (
    <main className="mx-auto max-w-5xl space-y-6 px-5 py-9 sm:px-8">
      <header>
        <p className="text-xs font-semibold uppercase tracking-[0.14em] text-sky-300">Resume</p>
        <h1 className="mt-2 text-3xl font-semibold tracking-tight text-white">Your experience, clearly presented.</h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-400">Review the details used for job matching and get practical suggestions. Your resume is not rewritten or submitted.</p>
      </header>

      <form onSubmit={handleUpload} className="rounded-xl border border-slate-800 bg-slate-900 p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
          <div className="space-y-2">
            <label htmlFor="resume-file" className="block text-sm font-medium text-slate-200">Master resume</label>
            <input
              id="resume-file"
              type="file"
              accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
              onChange={(event) => setFile(event.target.files?.[0] ?? null)}
              className="block w-full text-sm text-slate-300 file:mr-3 file:rounded-md file:border-0 file:bg-slate-800 file:px-3 file:py-2 file:text-sm file:font-medium file:text-slate-100 hover:file:bg-slate-700"
            />
            <p className="text-xs text-slate-500">PDF or DOCX · Maximum 10 MB</p>
            <p className="max-w-2xl text-xs leading-5 text-slate-500">Resume analysis uses the configured Ollama endpoint (localhost by default). If you configure a remote endpoint, resume text is shared with its operator.</p>
          </div>
          <button type="submit" disabled={uploading || !file} className="inline-flex min-h-10 items-center justify-center rounded-md bg-sky-400 px-4 py-2 text-sm font-semibold text-slate-950 transition hover:bg-sky-300 disabled:cursor-not-allowed disabled:opacity-50">
            {uploading ? "Reviewing resume…" : "Upload and review"}
          </button>
        </div>
        {(uploading || refreshingReview) && (
          <p role="status" className="mt-4 rounded-lg border border-sky-900/60 bg-sky-950/30 p-3 text-sm text-sky-200">
            Ollama is reviewing your resume in one bounded local AI pass. Keep this page open; the first review can take a little longer on CPU.
          </p>
        )}
        {errorMsg && <p role="alert" className="mt-4 rounded-lg border border-rose-900/70 bg-rose-950/40 p-3 text-sm text-rose-200">{errorMsg}</p>}
      </form>

      {loadingSavedResume && <p className="text-sm text-slate-400" role="status">Loading your saved resume…</p>}
      {!loadingSavedResume && !result?.resumeId && !errorMsg && (
        <section className="rounded-xl border border-slate-800 bg-slate-900/70 p-6">
          <h2 className="font-semibold text-white">Start with your master resume</h2>
          <p className="mt-2 text-sm leading-6 text-slate-400">We will extract a profile for you to review before using it to match roles. Check that the skills and experience are accurate.</p>
        </section>
      )}

      {result?.resumeId && (
        <section className="space-y-4" aria-labelledby="resume-review-title">
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-800 bg-slate-900 p-5">
            <div className="min-w-0">
              <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Current master resume</p>
              <h2 id="resume-review-title" className="mt-1 truncate text-base font-semibold text-white">{result.fileName}</h2>
            </div>
            <div className="flex flex-wrap items-center gap-4">
              <button
                type="button"
                onClick={handleRefreshReview}
                disabled={refreshingReview || uploading}
                className="inline-flex min-h-10 items-center justify-center rounded-md border border-slate-700 px-3 py-2 text-sm font-medium text-slate-200 transition hover:border-slate-600 hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {refreshingReview ? "Refreshing…" : "Refresh review"}
              </button>
              {score !== undefined && <div className="min-w-40">
                <div className="flex items-center justify-between gap-3 text-xs">
                  <span className="text-slate-400">Resume review</span>
                  <span className="font-semibold tabular-nums text-slate-200">{score}/100</span>
                </div>
                <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-slate-800" role="progressbar" aria-label="Resume review score" aria-valuemin={0} aria-valuemax={100} aria-valuenow={score}>
                  <div className="h-full rounded-full bg-sky-400" style={{ width: `${Math.min(100, Math.max(0, score))}%` }} />
                </div>
                <p className="mt-1 text-right text-[11px] text-slate-500">Guidance, not an ATS result</p>
              </div>}
            </div>
          </div>

          {result.profile && (
            <section className="rounded-xl border border-slate-800 bg-slate-900 p-5 sm:p-6">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Profile extracted from your resume</p>
                  <h3 className="mt-1 text-lg font-semibold text-white">{result.profile.headline || "Professional profile"}</h3>
                  {result.profile.summary && <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-300">{result.profile.summary}</p>}
                  <p className="mt-2 text-xs text-slate-500">Profile facts are extracted deterministically; AI coaching is shown below when available.</p>
                </div>
                {result.profile.yearsOfExperience != null && (
                  <p className="rounded-md border border-slate-700 px-3 py-2 text-sm text-slate-300">
                    <span className="font-semibold text-white">{result.profile.yearsOfExperience}</span> years experience
                  </p>
                )}
              </div>
              <div className="mt-5 border-t border-slate-800 pt-4">
                <h4 className="text-sm font-medium text-slate-200">Skills found</h4>
                {(result.profile.skills ?? []).length ? (
                  <div className="mt-3 flex flex-wrap gap-2">
                    {result.profile.skills?.map((skill) => <span key={skill} className="rounded-md border border-slate-700 bg-slate-950 px-2.5 py-1 text-xs text-slate-200">{skill}</span>)}
                  </div>
                ) : <p className="mt-2 text-sm text-slate-400">No skills detected. Check the resume text below.</p>}
              </div>
              {((result.profile.preferredRoles ?? []).length > 0 || (result.profile.locations ?? []).length > 0) && (
                <div className="mt-4 flex flex-wrap gap-x-8 gap-y-3 border-t border-slate-800 pt-4 text-sm">
                  {(result.profile.preferredRoles ?? []).length > 0 && <p><span className="text-slate-500">Possible roles </span><span className="text-slate-300">{result.profile.preferredRoles?.join(", ")}</span></p>}
                  {(result.profile.locations ?? []).length > 0 && <p><span className="text-slate-500">Locations found </span><span className="text-slate-300">{result.profile.locations?.join(", ")}</span></p>}
                </div>
              )}
            </section>
          )}

          {result.analysis && (
            <section className="rounded-xl border border-slate-800 bg-slate-900 p-5 sm:p-6">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <p className="text-xs font-medium uppercase tracking-wide text-slate-500">Resume feedback</p>
                  <h3 className="mt-1 text-lg font-semibold text-white">Recommended improvements</h3>
                  <p className="mt-1 text-sm text-slate-400">Suggestions to consider and verify. Keep only what accurately reflects your experience.</p>
                  {result.analysis.aiMessage && <p className="mt-2 text-xs text-slate-500">Resume coach: {result.analysis.aiStatus === "ACTIVE" ? "Ollama active" : `deterministic fallback (${result.analysis.aiStatus?.toLowerCase()})`} — {result.analysis.aiMessage}</p>}
                </div>
                {result.analysis.missingMeasurableImpactCount != null && (
                  <span className="rounded-md border border-slate-700 px-3 py-2 text-xs text-slate-300">
                    {result.analysis.missingMeasurableImpactCount} bullets may benefit from a real, verifiable outcome
                  </span>
                )}
              </div>
              {recommendations.length ? (
                <ul className="mt-5 space-y-3">
                  {recommendations.map((recommendation, index) => (
                    <li key={`${index}-${recommendation}`} className="flex gap-3 text-sm leading-6 text-slate-300">
                      <span className="mt-2 size-1.5 shrink-0 rounded-full bg-sky-400" aria-hidden="true" />
                      <span>{recommendation}</span>
                    </li>
                  ))}
                </ul>
              ) : <p className="mt-4 text-sm text-slate-400">No specific improvements were identified.</p>}
              {(result.analysis.missingRelevantKeywords ?? []).length > 0 && (
                <div className="mt-5 border-t border-slate-800 pt-4">
                  <p className="text-sm font-medium text-slate-200">Keywords to check against your real experience</p>
                  <div className="mt-3 flex flex-wrap gap-2">
                    {result.analysis.missingRelevantKeywords?.map((keyword) => <span key={keyword} className="rounded-md border border-amber-900/70 bg-amber-950/30 px-2.5 py-1 text-xs text-amber-200">{keyword}</span>)}
                  </div>
                </div>
              )}
            </section>
          )}

          {result.extractedTextPreview && (
            <details className="rounded-xl border border-slate-800 bg-slate-900 px-5 py-4">
              <summary className="cursor-pointer text-sm font-medium text-slate-300 hover:text-white">Check extracted text</summary>
              <pre className="mt-4 max-h-72 overflow-auto whitespace-pre-wrap border-t border-slate-800 pt-4 text-xs leading-5 text-slate-400">{result.extractedTextPreview}</pre>
            </details>
          )}
        </section>
      )}
    </main>
  );
}
