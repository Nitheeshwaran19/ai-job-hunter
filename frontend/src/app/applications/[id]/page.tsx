"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface AppEvent { id: number; fromStatus: string; toStatus: string; details: string; createdAt: string; }
interface ApplicationDetail {
  id: number;
  jobTitle: string;
  company: string;
  applyUrl: string;
  status: string;
  tailoredResumeText: string | null;
  coverLetterText: string | null;
  tailoringNotesJson: string | null;
  missingAnswersJson: string | null;
  events: AppEvent[];
}
const nextStatuses: Record<string, string[]> = {
  TAILORED: ["NEEDS_USER_INPUT", "READY_TO_APPLY", "MANUAL_REQUIRED"],
  NEEDS_USER_INPUT: ["READY_TO_APPLY", "MANUAL_REQUIRED"],
  READY_TO_APPLY: ["APPLIED", "MANUAL_REQUIRED"],
  MANUAL_REQUIRED: ["APPLIED"],
  APPLIED: ["INTERVIEW", "REJECTED", "OFFER"],
  INTERVIEW: ["REJECTED", "OFFER"],
};

export default function ApplicationDetailPage() {
  const params = useParams<{ id: string }>();
  const [application, setApplication] = useState<ApplicationDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [updating, setUpdating] = useState(false);

  const loadApplication = async (id: string) => {
    const response = await fetch(`${API_BASE_URL}/api/v1/applications/${id}`, { cache: "no-store" });
    const data = await response.json();
    if (!response.ok) throw new Error(data.message ?? "Application not found.");
    setApplication(data);
  };

  useEffect(() => {
    if (!params?.id) return;
    loadApplication(params.id).catch((cause: unknown) => setError(cause instanceof Error ? cause.message : "Could not load application."));
  }, [params?.id]);

  async function updateStatus(status: string) {
    if (!application) return;
    setUpdating(true);
    setError(null);
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/applications/${application.id}/status`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ status, details: `Marked ${status.replaceAll("_", " ").toLowerCase()} by user in the tracker.` }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not update application status.");
      setApplication(data);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not update application status.");
    } finally {
      setUpdating(false);
    }
  }

  return (
    <main className="mx-auto max-w-4xl px-6 py-10 space-y-6">
      <div className="flex items-center justify-between">
        <Link href="/applications" className="text-sm text-sky-400 hover:text-sky-300">&larr; Back to Applications</Link>
        <div className="flex items-center gap-2">
          {application && (nextStatuses[application.status] ?? []).length > 0 && <label className="text-xs text-slate-400"><span className="sr-only">Update application status</span><select value="" disabled={updating} onChange={(event) => { if (event.target.value) void updateStatus(event.target.value); }} className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-white"><option value="">Update status…</option>{nextStatuses[application.status].map((status) => <option key={status} value={status}>{status.replaceAll("_", " ")}</option>)}</select></label>}
          {application?.applyUrl && <a href={application.applyUrl} target="_blank" rel="noreferrer" className="rounded-lg bg-sky-400 px-4 py-2 text-sm font-semibold text-slate-950 hover:bg-sky-300">Open Apply URL</a>}
        </div>
      </div>
      {error && <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{error}</p>}
      {!application ? (
        <p className="text-sm text-slate-400">Loading application...</p>
      ) : (
        <div className="space-y-5">
          <div className="rounded-2xl border border-slate-800 bg-slate-900 p-6 space-y-2">
            <h1 className="text-2xl font-bold text-white">{application.jobTitle}</h1>
            <p className="text-sm text-slate-300">{application.company} &bull; Status: <span className="font-mono text-sky-300">{application.status}</span></p>
            {application.missingAnswersJson && <p className="text-xs text-amber-300">Missing profile answers: {application.missingAnswersJson}</p>}
            <p className="text-xs leading-5 text-slate-400">Changing a tracker status records your update; it does not submit an application to the employer.</p>
          </div>
          {application.tailoredResumeText && <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 space-y-2"><h2 className="text-base font-semibold text-white">Tailored Resume (Grounded in Master Resume)</h2><pre className="whitespace-pre-wrap rounded-lg border border-slate-800 bg-slate-950 p-4 text-xs text-slate-200">{application.tailoredResumeText}</pre></div>}
          {application.coverLetterText && <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 space-y-2"><h2 className="text-base font-semibold text-white">Cover Letter</h2><pre className="whitespace-pre-wrap rounded-lg border border-slate-800 bg-slate-950 p-4 text-xs text-slate-200">{application.coverLetterText}</pre></div>}
          {application.events && application.events.length > 0 && <div className="rounded-xl border border-slate-800 bg-slate-900 p-6 space-y-2"><h2 className="text-base font-semibold text-white">Workflow Audit Log</h2><ul className="space-y-2 text-xs text-slate-300">{application.events.map((event) => <li key={event.id} className="rounded border border-slate-800 bg-slate-950 p-3"><span className="font-mono text-sky-300">{event.fromStatus || "START"} -&gt; {event.toStatus}</span> &mdash; {event.details}</li>)}</ul></div>}
        </div>
      )}
    </main>
  );
}
