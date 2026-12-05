"use client";

import Link from "next/link";
import { useEffect, useState } from "react";

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface ProfileData {
  found?: boolean;
  headline?: string;
  summary?: string;
  yearsOfExperience?: number | null;
  currentLocation?: string | null;
  preferredLocations?: string | null;
  remotePreference?: string | null;
  noticePeriodDays?: number | null;
  workAuthorization?: string | null;
  expectedCompensation?: string | null;
  structuredJson?: string | null;
}

function getExtractedList(raw: string | null | undefined, key: string): string[] {
  if (!raw) return [];
  try {
    const data: unknown = JSON.parse(raw);
    if (typeof data !== "object" || data === null || !(key in data)) return [];
    const value = (data as Record<string, unknown>)[key];
    return Array.isArray(value) ? value.filter((item): item is string => typeof item === "string") : [];
  } catch {
    return [];
  }
}

export default function ProfilePage() {
  const [profile, setProfile] = useState<ProfileData | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetch(`${API_BASE_URL}/api/v1/profile`, { cache: "no-store" })
      .then(async (response) => {
        const data = (await response.json()) as ProfileData & { message?: string };
        if (!response.ok) throw new Error(data.message ?? "Could not load candidate profile.");
        setProfile(data);
      })
      .catch((cause: unknown) => setError(cause instanceof Error ? cause.message : "Could not load candidate profile."));
  }, []);

  const skills = getExtractedList(profile?.structuredJson, "skills");
  const roles = getExtractedList(profile?.structuredJson, "preferredRoles");

  return (
    <main className="mx-auto max-w-5xl space-y-6 px-5 py-10 sm:px-8">
      <header>
        <p className="text-xs font-semibold uppercase tracking-wider text-sky-400">Your starting point</p>
        <h1 className="mt-1 text-3xl font-bold text-white">Candidate profile</h1>
        <p className="mt-2 text-sm text-slate-400">Resume-derived details are shown separately from preferences you maintain.</p>
      </header>
      {error && <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{error}</p>}
      {!profile && !error ? <p className="text-sm text-slate-400">Loading profile…</p> : profile?.found === false ? (
        <section className="rounded-2xl border border-slate-800 bg-slate-900 p-6">
          <h2 className="text-lg font-semibold text-white">Start with your resume</h2>
          <p className="mt-2 text-sm text-slate-400">Upload a PDF or DOCX to extract a profile and get a first-pass analysis.</p>
          <Link href="/resume" className="mt-4 inline-flex rounded-lg bg-sky-400 px-4 py-2 text-sm font-bold text-slate-950">Upload resume</Link>
        </section>
      ) : profile ? (
        <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
          <section className="rounded-2xl border border-slate-800 bg-slate-900 p-6">
            <p className="text-xs font-semibold uppercase tracking-wider text-sky-300">Resume-derived</p>
            <h2 className="mt-2 text-xl font-bold text-white">{profile.headline ?? "Candidate"}</h2>
            <p className="mt-3 whitespace-pre-line text-sm leading-6 text-slate-300">{profile.summary || "No summary extracted yet."}</p>
            <dl className="mt-5 grid gap-3 sm:grid-cols-2">
              {[
                ["Experience", profile.yearsOfExperience == null ? "Not specified" : `${profile.yearsOfExperience} years`],
                ["Current location", profile.currentLocation || "Not specified"],
                ["Preferred locations", profile.preferredLocations || "Not specified"],
                ["Target roles", roles.join(", ") || "Not specified"],
              ].map(([label, value]) => (
                <div key={label} className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
                  <dt className="text-xs text-slate-500">{label}</dt>
                  <dd className="mt-1 text-sm text-slate-200">{value}</dd>
                </div>
              ))}
            </dl>
            <div className="mt-5">
              <h3 className="text-sm font-semibold text-white">Detected skills</h3>
              {skills.length ? <div className="mt-3 flex flex-wrap gap-2">{skills.map((skill) => <span key={skill} className="rounded-full border border-sky-500/20 bg-sky-500/10 px-3 py-1 text-xs font-medium text-sky-200">{skill}</span>)}</div> : <p className="mt-2 text-sm text-slate-400">No skills detected. Review the resume analysis or update target skills in settings.</p>}
            </div>
          </section>
          <aside className="rounded-2xl border border-slate-800 bg-slate-900 p-6">
            <p className="text-xs font-semibold uppercase tracking-wider text-violet-300">Search preferences</p>
            <h2 className="mt-2 text-lg font-semibold text-white">Application essentials</h2>
            <dl className="mt-4 space-y-3 text-sm">
              {[
                ["Work authorization", profile.workAuthorization || "Needs your input"],
                ["Notice period", profile.noticePeriodDays == null ? "Needs your input" : `${profile.noticePeriodDays} days`],
                ["Work mode", profile.remotePreference || "Not specified"],
                ["Expected compensation", profile.expectedCompensation || "Not specified"],
              ].map(([label, value]) => <div key={label} className="flex items-start justify-between gap-3 border-b border-slate-800 pb-3"><dt className="text-slate-400">{label}</dt><dd className="text-right text-slate-200">{value}</dd></div>)}
            </dl>
            <p className="mt-4 text-xs leading-5 text-slate-400">These preferences are not inferred from your resume. Confirm them before preparing applications.</p>
            <Link href="/settings" className="mt-4 inline-flex text-sm font-semibold text-sky-300 hover:text-sky-200">Edit profile and preferences →</Link>
          </aside>
        </div>
      ) : null}
    </main>
  );
}
