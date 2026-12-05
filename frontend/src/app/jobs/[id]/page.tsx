"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface JobDetail {
  id: number;
  title: string;
  company: string;
  location: string;
  workMode: string;
  applyUrl: string;
  source: string;
  status: string;
  matchScore: number | null;
  matchExplanation: string | null;
  matchedSkillsJson: string | null;
  missingSkillsJson: string | null;
  mandatorySatisfied: boolean | null;
  decision: string | null;
  descriptionText: string;
}

function parseSkills(value: string | null): string[] {
  if (!value) return [];
  try {
    const parsed = JSON.parse(value);
    return Array.isArray(parsed) ? parsed.map(String) : [];
  } catch {
    return [];
  }
}

export default function JobDetailPage() {
  const params = useParams<{ id: string }>();
  const [job, setJob] = useState<JobDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [applicationId, setApplicationId] = useState<number | null>(null);
  const [preparing, setPreparing] = useState(false);
  const [prepareMessage, setPrepareMessage] = useState<string | null>(null);

  useEffect(() => {
    if (!params?.id) return;
    fetch(`${API_BASE_URL}/api/v1/jobs/${params.id}`, { cache: "no-store" })
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) setError(data.message ?? data.error ?? "Job not found");
        else setJob(data);
      })
      .catch((exception) => setError(exception instanceof Error ? exception.message : "Error"));
  }, [params?.id]);

  async function prepareApplication() {
    if (!params?.id) return;
    setPreparing(true);
    setPrepareMessage(null);
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/applications/prepare/${params.id}`, { method: "POST" });
      const data = await response.json();
      if (!response.ok) {
        setPrepareMessage(data.message ?? data.error ?? "Unable to prepare application");
      } else {
        setApplicationId(data.id);
        setPrepareMessage(`Application prepared: ${data.status}${data.alreadyExisted ? " (already existed)" : ""}`);
      }
    } catch (exception) {
      setPrepareMessage(exception instanceof Error ? exception.message : "Unable to prepare application");
    } finally {
      setPreparing(false);
    }
  }

  return (
    <main className="mx-auto max-w-4xl px-6 py-10 space-y-6">
      <div className="flex items-center justify-between">
        <Link href="/jobs" className="text-sm text-sky-400 hover:text-sky-300">&larr; Back to Jobs</Link>
        <div className="flex items-center gap-3">
          {job?.applyUrl && <a href={job.applyUrl} target="_blank" rel="noreferrer" className="rounded-lg bg-sky-500 px-4 py-2 text-sm font-semibold text-slate-950 hover:bg-sky-400">Open Career Posting</a>}
          {job && <button type="button" onClick={prepareApplication} disabled={preparing} className="rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-4 py-2 text-sm font-semibold text-emerald-200 hover:bg-emerald-500/25 disabled:opacity-50">{preparing ? "Preparing..." : "Prepare / Apply"}</button>}
        </div>
      </div>
      {prepareMessage && <div className="rounded-lg border border-sky-500/30 bg-sky-500/10 px-4 py-3 text-sm text-sky-200">{prepareMessage}{applicationId !== null && <>{" "}<Link href={`/applications/${applicationId}`} className="font-semibold underline">View application</Link></>}</div>}
      {error ? (
        <p className="text-sm text-rose-400">{error}</p>
      ) : !job ? (
        <p className="text-sm text-slate-400">Loading job details...</p>
      ) : (
        <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 space-y-4">
          <div>
            <h1 className="text-2xl font-bold text-white">{job.title}</h1>
            <p className="mt-1 text-sm text-slate-300">{job.company} &bull; {job.location} ({job.workMode}) &bull; Source: {job.source}</p>
          </div>
          {job.matchExplanation && <div className="rounded-lg border border-slate-800 bg-slate-950 p-4 text-sm text-slate-200">{job.matchExplanation}</div>}
          {job.matchScore !== null && (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 text-sm">
              <div className="rounded-lg border border-slate-800 bg-slate-950 p-3"><span className="text-slate-400">Match Score: </span><strong className="text-emerald-300">{job.matchScore}/100</strong></div>
              <div className="rounded-lg border border-slate-800 bg-slate-950 p-3"><span className="text-slate-400">Decision: </span><strong className="text-violet-300">{job.decision ?? "Not matched"}</strong></div>
              <div className="rounded-lg border border-slate-800 bg-slate-950 p-3"><span className="text-slate-400">Mandatory: </span><strong className="text-white">{job.mandatorySatisfied == null ? "N/A" : job.mandatorySatisfied ? "Satisfied" : "Missing"}</strong></div>
            </div>
          )}
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 text-sm">
            <div className="rounded-lg border border-slate-800 bg-slate-950 p-3"><p className="text-emerald-300 font-semibold">Matched Skills</p><p className="mt-1 text-slate-300">{parseSkills(job.matchedSkillsJson).join(", ") || "None yet"}</p></div>
            <div className="rounded-lg border border-slate-800 bg-slate-950 p-3"><p className="text-amber-300 font-semibold">Missing Skills</p><p className="mt-1 text-slate-300">{parseSkills(job.missingSkillsJson).join(", ") || "None"}</p></div>
          </div>
          <div className="rounded-lg border border-slate-800 bg-slate-950 p-4 text-sm leading-relaxed text-slate-300 whitespace-pre-wrap">{job.descriptionText}</div>
        </div>
      )}
    </main>
  );
}
