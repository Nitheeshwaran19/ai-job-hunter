"use client";

import { useEffect, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface UploadResult {
  resumeId?: number;
  fileName?: string;
  fileSizeBytes?: number;
  extractedTextPreview?: string;
  profile?: { headline?: string; yearsOfExperience?: number | null; skills?: string[]; preferredRoles?: string[]; locations?: string[] };
  analysis?: { overallScore?: number; atsSuggestions?: string[]; missingMeasurableImpactCount?: number; missingRelevantKeywords?: string[]; improvementPoints?: string[] };
  message?: string;
  error?: string;
}

export default function ResumePage() {
  const [file, setFile] = useState<File | null>(null);
  const [uploading, setUploading] = useState(false);
  const [result, setResult] = useState<UploadResult | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [showTextPreview, setShowTextPreview] = useState(false);

  useEffect(() => {
    fetch(`${API_BASE_URL}/api/v1/resumes/master`, { cache: "no-store" })
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.message ?? `Could not load resume (HTTP ${response.status}).`);
        if (data?.id) setResult({
          resumeId: data.id,
          fileName: data.fileName,
          fileSizeBytes: data.fileSizeBytes,
          extractedTextPreview: typeof data.rawText === "string" ? data.rawText.slice(0, 500) : "",
          analysis: typeof data.analysisJson === "string" && data.analysisJson ? JSON.parse(data.analysisJson) : undefined,
        });
      })
      .catch((error: unknown) => setErrorMsg(error instanceof Error ? error.message : "Could not load saved resume."));
  }, []);

  async function handleUpload(event: React.FormEvent) {
    event.preventDefault();
    if (!file) {
      setErrorMsg("Please select a .pdf or .docx resume file first.");
      return;
    }
    setUploading(true);
    setErrorMsg(null);
    try {
      const formData = new FormData();
      formData.append("file", file);
      const response = await fetch(`${API_BASE_URL}/api/v1/resumes/upload`, { method: "POST", body: formData });
      const data = (await response.json()) as UploadResult;
      if (!response.ok) setErrorMsg(data.message ?? data.error ?? `Upload failed (HTTP ${response.status})`);
      else setResult(data);
    } catch (error) {
      setErrorMsg(error instanceof Error ? error.message : "Upload error");
    } finally {
      setUploading(false);
    }
  }

  return (
    <main className="mx-auto max-w-4xl px-6 py-10 space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-sky-400">Step 3 - Master Resume &amp; Analyzer</p>
          <h1 className="mt-1 text-3xl font-bold text-white">Resume &amp; Analysis</h1>
          <p className="mt-2 text-sm text-slate-400">Upload your source resume to inspect its extraction and quality signals.</p>
        </div>
      </div>
      <form onSubmit={handleUpload} className="rounded-2xl border border-slate-800 bg-slate-900/80 p-6 space-y-4">
        <label className="block text-sm font-medium text-slate-200">Upload Master Resume (.pdf or .docx, max 10MB)</label>
        <div className="flex flex-wrap items-center gap-4">
          <input type="file" accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            onChange={(event) => setFile(event.target.files?.[0] ?? null)}
            className="text-sm text-slate-300 file:mr-4 file:rounded-lg file:border-0 file:bg-slate-800 file:px-4 file:py-2 file:text-sm file:font-medium file:text-slate-100" />
          <button type="submit" disabled={uploading} className="rounded-lg bg-sky-500 px-4 py-2 text-sm font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50">
            {uploading ? "Analyzing..." : "Upload &amp; Analyze"}
          </button>
        </div>
        {errorMsg && <p className="text-sm text-rose-400">{errorMsg}</p>}
      </form>
      {result?.resumeId && (
        <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div><h2 className="text-lg font-semibold text-white">{result.fileName}</h2><p className="text-xs text-slate-400">Resume ID #{result.resumeId} ({result.fileSizeBytes} bytes)</p></div>
            {result.analysis?.overallScore !== undefined && <span className="rounded-full bg-emerald-500/15 px-3 py-1 text-xs font-semibold text-emerald-300">Resume Score: {result.analysis.overallScore}/100</span>}
          </div>
          {result.profile && (
            <div className="rounded-lg border border-slate-800 bg-slate-950 p-4 space-y-2 text-sm">
              <div className="font-semibold text-sky-300">Extracted Candidate Profile (Grounded in Resume)</div>
              <p className="text-slate-200">Headline: {result.profile.headline ?? "N/A"}</p>
              <div>
                <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">Detected skills</p>
                {(result.profile.skills ?? []).length ? <div className="mt-2 flex flex-wrap gap-2">{result.profile.skills?.map((skill) => <span key={skill} className="rounded-full border border-sky-500/20 bg-sky-500/10 px-3 py-1 text-xs text-sky-200">{skill}</span>)}</div> : <p className="mt-1 text-slate-400">None detected</p>}
              </div>
              <p className="text-slate-300">Suggested Target Roles: {(result.profile.preferredRoles ?? []).join(", ") || "N/A"}</p>
            </div>
          )}
          {result.analysis && (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 text-sm">
              <div className="rounded-lg border border-slate-800 bg-slate-950 p-4 space-y-2">
                <h3 className="font-semibold text-white">ATS &amp; Formatting</h3>
                <ul className="list-disc pl-5 text-slate-300 space-y-1">{(result.analysis.atsSuggestions ?? []).map((item, index) => <li key={index}>{item}</li>)}</ul>
              </div>
              <div className="rounded-lg border border-slate-800 bg-slate-950 p-4 space-y-2">
                <h3 className="font-semibold text-white">Improvement Points &amp; Keywords</h3>
                <p className="text-xs text-slate-400">Bullets missing explicit metrics: {result.analysis.missingMeasurableImpactCount ?? 0}</p>
                <p className="text-xs text-slate-400">Missing keyword ideas: {(result.analysis.missingRelevantKeywords ?? []).join(", ") || "None"}</p>
                <ul className="list-disc pl-5 text-slate-300 space-y-1">{(result.analysis.improvementPoints ?? []).map((item, index) => <li key={index}>{item}</li>)}</ul>
              </div>
            </div>
          )}
          {result.extractedTextPreview && (
            <section className="rounded-lg border border-slate-800 bg-slate-950 p-4">
              <button type="button" onClick={() => setShowTextPreview(!showTextPreview)} className="text-sm font-semibold text-sky-300 hover:text-sky-200">
                {showTextPreview ? "Hide extracted text preview" : "Show extracted text preview"}
              </button>
              {showTextPreview && <pre className="mt-3 max-h-72 overflow-auto whitespace-pre-wrap border-t border-slate-800 pt-3 text-xs leading-5 text-slate-300">{result.extractedTextPreview}</pre>}
            </section>
          )}
        </div>
      )}
    </main>
  );
}
