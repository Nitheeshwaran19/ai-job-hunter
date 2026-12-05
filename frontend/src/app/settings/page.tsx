"use client";

import { useEffect, useState } from "react";
import { API_BASE_URL, apiFetch } from "../../lib/api";

interface SettingsState {
  currentLocation: string;
  preferredLocations: string;
  remotePreference: string;
  noticePeriodDays: string;
  workAuthorization: string;
  sponsorshipRequired: boolean;
  relocationWilling: boolean;
  expectedCompensation: string;
  targetRoles: string;
  requiredSkills: string;
  autoApplyMinScore: number;
  reviewMinScore: number;
  weightSkills: number;
  weightExperience: number;
  weightRole: number;
  weightLocation: number;
  weightEducationDomain: number;
}

const defaultState: SettingsState = {
  currentLocation: "", preferredLocations: "", remotePreference: "HYBRID",
  noticePeriodDays: "", workAuthorization: "", sponsorshipRequired: false,
  relocationWilling: true, expectedCompensation: "", targetRoles: "",
  requiredSkills: "", autoApplyMinScore: 85, reviewMinScore: 70,
  weightSkills: 45, weightExperience: 25, weightRole: 10,
  weightLocation: 10, weightEducationDomain: 10,
};

export default function SettingsPage() {
  const [form, setForm] = useState<SettingsState>(defaultState);
  const [savedMessage, setSavedMessage] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch(`${API_BASE_URL}/api/v1/settings`, { cache: "no-store" })
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.message ?? "Could not load settings.");
        return data;
      })
      .then((data) => setForm({
        currentLocation: data.currentLocation ?? "", preferredLocations: data.preferredLocations ?? "",
        remotePreference: data.remotePreference ?? "HYBRID",
        noticePeriodDays: data.noticePeriodDays == null ? "" : String(data.noticePeriodDays),
        workAuthorization: data.workAuthorization ?? "", sponsorshipRequired: Boolean(data.sponsorshipRequired),
        relocationWilling: data.relocationWilling == null ? true : Boolean(data.relocationWilling),
        expectedCompensation: data.expectedCompensation ?? "", targetRoles: data.targetRoles ?? "",
        requiredSkills: data.requiredSkills ?? "", autoApplyMinScore: data.autoApplyMinScore ?? 85,
        reviewMinScore: data.reviewMinScore ?? 70, weightSkills: data.weightSkills ?? 45,
        weightExperience: data.weightExperience ?? 25, weightRole: data.weightRole ?? 10,
        weightLocation: data.weightLocation ?? 10, weightEducationDomain: data.weightEducationDomain ?? 10,
      }))
      .catch((error: unknown) => setLoadError(error instanceof Error ? error.message : "Could not load settings."));
  }, []);

  async function handleSave(event: React.FormEvent) {
    event.preventDefault();
    setSaving(true);
    setSavedMessage(null);
    try {
      const payload = { ...form, noticePeriodDays: form.noticePeriodDays ? Number(form.noticePeriodDays) : null };
      const response = await apiFetch(`${API_BASE_URL}/api/v1/settings`, {
        method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(payload),
      });
      const data = await response.json();
      setSavedMessage(response.ok ? "Profile and matching preferences saved." : data.message ?? "Could not save settings.");
    } catch (error) {
      setSavedMessage(error instanceof Error ? error.message : "Could not save settings.");
    } finally {
      setSaving(false);
    }
  }

  function numberField(key: keyof SettingsState, label: string) {
    return (
      <div>
        <label className="block text-xs text-slate-400 mb-1">{label}</label>
        <input type="number" value={Number(form[key])} onChange={(event) => setForm({ ...form, [key]: Number(event.target.value) })}
          min={0} max={100}
          className="w-full rounded-md border border-slate-700 bg-slate-950 px-3 py-2 text-white" />
      </div>
    );
  }

  return (
    <main className="mx-auto max-w-4xl px-6 py-10 space-y-6">
      <div className="flex items-center justify-between">
        <div><p className="text-xs font-semibold uppercase tracking-wider text-sky-300">Search preferences</p>        <h1 className="mt-1 text-3xl font-semibold tracking-tight text-white">Settings</h1>
        <p className="mt-2 text-sm text-slate-400">Keep profile answers and matching preferences current.</p></div>
      </div>
      {loadError && <p role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-sm text-rose-200">{loadError}</p>}
      <form onSubmit={handleSave} className="rounded-xl border border-slate-800 bg-slate-900 p-5 space-y-5 text-sm sm:p-6">
        <section>
          <h2 className="mb-1 text-sm font-semibold text-white">Profile and preferences</h2>
          <p className="mb-4 text-xs leading-5 text-slate-400">These details help rank jobs and prepare application drafts. Keep answers accurate; missing information is never guessed.</p>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <TextField label="Current Location" value={form.currentLocation} onChange={(value) => setForm({ ...form, currentLocation: value })} />
          <TextField label="Preferred Locations (comma-separated)" value={form.preferredLocations} onChange={(value) => setForm({ ...form, preferredLocations: value })} />
          <TextField label="Notice Period (days)" value={form.noticePeriodDays} onChange={(value) => setForm({ ...form, noticePeriodDays: value })} type="number" />
          <TextField label="Work Authorization" value={form.workAuthorization} onChange={(value) => setForm({ ...form, workAuthorization: value })} />
          <TextField label="Remote Preference" value={form.remotePreference} onChange={(value) => setForm({ ...form, remotePreference: value })} />
          <TextField label="Expected Compensation" value={form.expectedCompensation} onChange={(value) => setForm({ ...form, expectedCompensation: value })} />
          <TextField label="Target Roles (comma-separated)" value={form.targetRoles} onChange={(value) => setForm({ ...form, targetRoles: value })} />
          <TextField label="Core / Required Resume Skills (comma-separated)" value={form.requiredSkills} onChange={(value) => setForm({ ...form, requiredSkills: value })} />
        </div>
        <div className="mt-4 flex flex-wrap gap-5">
          <label className="flex items-center gap-2 text-slate-300"><input type="checkbox" checked={form.sponsorshipRequired} onChange={(event) => setForm({ ...form, sponsorshipRequired: event.target.checked })} className="accent-sky-400" />Sponsorship required</label>
          <label className="flex items-center gap-2 text-slate-300"><input type="checkbox" checked={form.relocationWilling} onChange={(event) => setForm({ ...form, relocationWilling: event.target.checked })} className="accent-sky-400" />Open to relocation</label>
        </div>
        </section>
        <section className="border-t border-slate-800 pt-5">
          <h2 className="mb-3 text-sm font-semibold text-white">Matching weights and thresholds</h2>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
          {numberField("weightSkills", "Skills %")}
          {numberField("weightExperience", "Experience %")}
          {numberField("weightRole", "Role %")}
          {numberField("weightLocation", "Location %")}
          {numberField("weightEducationDomain", "Domain %")}
        </div>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          {numberField("autoApplyMinScore", "Auto-apply threshold")}
          {numberField("reviewMinScore", "Review threshold")}
        </div>
        </section>
        <button type="submit" disabled={saving} className="rounded-lg bg-sky-500 px-4 py-2 font-semibold text-slate-950 disabled:opacity-50">{saving ? "Saving..." : "Save Settings"}</button>
        {savedMessage && <p className="text-sky-300">{savedMessage}</p>}
      </form>
    </main>
  );
}

function TextField({ label, value, onChange, type = "text" }: { label: string; value: string; onChange: (value: string) => void; type?: string }) {
  return <div><label className="block text-slate-300 mb-1">{label}</label><input type={type} value={value} onChange={(event) => onChange(event.target.value)} className="w-full rounded border border-slate-700 bg-slate-950 px-3 py-2 text-white" /></div>;
}
