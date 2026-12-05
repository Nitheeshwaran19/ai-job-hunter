"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { API_BASE_URL, apiFetch } from "../lib/api";
import { useAuth } from "./AuthProvider";

type RegistrationStep = "details" | "code" | "password";

export default function AccountForm({ mode }: { mode: "login" | "register" }) {
  const isRegister = mode === "register";
  const router = useRouter();
  const { refreshAccount } = useAuth();
  const [step, setStep] = useState<RegistrationStep>("details");
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [verificationToken, setVerificationToken] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function sendCode(event?: React.FormEvent<HTMLFormElement>) {
    event?.preventDefault();
    setError(null);
    setNotice(null);
    setSubmitting(true);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/register`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ fullName, email }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not send a verification code.");
      setStep("code");
      setNotice(data.message ?? "Check your inbox for a verification code.");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not send a verification code.");
    } finally {
      setSubmitting(false);
    }
  }

  async function verifyCode(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setNotice(null);
    setSubmitting(true);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/register/verify`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, code }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "That code is invalid or expired.");
      setVerificationToken(data.verificationToken);
      setStep("password");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not verify that code.");
    } finally {
      setSubmitting(false);
    }
  }

  async function finishRegistration(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (password !== confirmPassword) {
      setError("Passwords do not match.");
      return;
    }
    setSubmitting(true);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/register/complete`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, verificationToken, password }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not finish creating your account.");
      await refreshAccount();
      router.replace("/");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not finish creating your account.");
    } finally {
      setSubmitting(false);
    }
  }

  async function signIn(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password }),
      });
      const data = await response.json();
      if (!response.ok) throw new Error(data.message ?? "Could not sign in.");
      await refreshAccount();
      router.replace("/");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Something went wrong. Please try again.");
    } finally {
      setSubmitting(false);
    }
  }

  function changeEmail() {
    setStep("details");
    setCode("");
    setVerificationToken("");
    setPassword("");
    setConfirmPassword("");
    setNotice(null);
    setError(null);
  }

  const title = !isRegister
    ? "Sign in to your account"
    : step === "details"
      ? "Create your account"
      : step === "code"
        ? "Verify your email"
        : "Set your password";
  const subtitle = !isRegister
    ? "Pick up your job search where you left off."
    : step === "details"
      ? "We’ll verify your email before creating your private workspace."
      : step === "code"
        ? `Enter the 6-digit code sent to ${email}. It expires in 10 minutes.`
        : "Choose a password to secure your account.";

  return (
    <main className="grid min-h-[calc(100vh-2rem)] place-items-center px-5 py-10">
      <section className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-7 shadow-2xl shadow-black/20 sm:p-9">
        <Link href="/" className="inline-flex items-center gap-3" aria-label="AI Job Hunter">
          <span className="grid size-10 place-items-center rounded-lg border border-sky-400/30 bg-sky-400/10 font-semibold text-sky-300">J</span>
          <span className="text-sm font-semibold text-white">AI Job Hunter</span>
        </Link>
        <p className="mt-8 text-xs font-semibold uppercase tracking-[0.14em] text-sky-300">
          {isRegister ? "Your career workspace" : "Welcome back"}
        </p>
        <h1 className="mt-2 text-2xl font-semibold tracking-tight text-white">{title}</h1>
        <p className="mt-2 text-sm leading-6 text-slate-400">{subtitle}</p>

        {isRegister && (
          <ol aria-label="Registration progress" className="mt-6 grid grid-cols-3 gap-2">
            {["Your details", "Verify email", "Set password"].map((label, index) => {
              const activeIndex = step === "details" ? 0 : step === "code" ? 1 : 2;
              return (
                <li key={label} className={`rounded-md border px-2 py-2 text-center text-xs ${index <= activeIndex ? "border-sky-400/30 bg-sky-400/10 text-sky-200" : "border-slate-800 text-slate-500"}`}>
                  {index + 1}. {label}
                </li>
              );
            })}
          </ol>
        )}

        {(!isRegister || step === "details") && (
          <form className="mt-7 space-y-4" onSubmit={isRegister ? sendCode : signIn}>
            {isRegister && (
              <label className="block text-sm font-medium text-slate-200">
                Full name
                <input
                  autoComplete="name"
                  required
                  maxLength={255}
                  value={fullName}
                  onChange={(event) => setFullName(event.target.value)}
                  className="mt-2 min-h-11 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-white placeholder:text-slate-500"
                />
              </label>
            )}
            <label className="block text-sm font-medium text-slate-200">
              Email
              <input
                type="email"
                autoComplete="email"
                required
                maxLength={255}
                value={email}
                onChange={(event) => setEmail(event.target.value)}
                className="mt-2 min-h-11 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-white placeholder:text-slate-500"
              />
            </label>
            {!isRegister && (
              <label className="block text-sm font-medium text-slate-200">
                Password
                <input
                  type="password"
                  autoComplete="current-password"
                  required
                  maxLength={72}
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  className="mt-2 min-h-11 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-white placeholder:text-slate-500"
                />
              </label>
            )}
            {notice && <p role="status" className="rounded-lg border border-sky-900/70 bg-sky-950/30 p-3 text-sm text-sky-200">{notice}</p>}
            {error && <p role="alert" className="rounded-lg border border-rose-900/70 bg-rose-950/40 p-3 text-sm text-rose-200">{error}</p>}
            <button type="submit" disabled={submitting} className="min-h-11 w-full rounded-lg bg-sky-400 px-4 font-semibold text-slate-950 transition hover:bg-sky-300 disabled:cursor-not-allowed disabled:opacity-60">
              {submitting ? "Please wait…" : isRegister ? "Email me a verification code" : "Sign in"}
            </button>
          </form>
        )}

        {isRegister && step === "code" && (
          <form className="mt-7 space-y-4" onSubmit={verifyCode}>
            <label className="block text-sm font-medium text-slate-200">
              Email verification code
              <input
                type="text"
                inputMode="numeric"
                autoComplete="one-time-code"
                pattern="[0-9]{6}"
                maxLength={6}
                required
                value={code}
                onChange={(event) => setCode(event.target.value.replace(/\D/g, "").slice(0, 6))}
                className="mt-2 min-h-12 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-center text-xl tracking-[0.4em] text-white placeholder:text-slate-500"
              />
            </label>
            {notice && <p role="status" className="rounded-lg border border-sky-900/70 bg-sky-950/30 p-3 text-sm text-sky-200">{notice}</p>}
            {error && <p role="alert" className="rounded-lg border border-rose-900/70 bg-rose-950/40 p-3 text-sm text-rose-200">{error}</p>}
            <button type="submit" disabled={submitting || code.length !== 6} className="min-h-11 w-full rounded-lg bg-sky-400 px-4 font-semibold text-slate-950 transition hover:bg-sky-300 disabled:cursor-not-allowed disabled:opacity-60">
              {submitting ? "Checking code…" : "Verify email"}
            </button>
            <div className="flex items-center justify-between text-sm">
              <button type="button" onClick={changeEmail} className="text-slate-400 hover:text-white">Change email</button>
              <button type="button" onClick={() => void sendCode()} disabled={submitting} className="font-medium text-sky-300 hover:text-sky-200 disabled:opacity-50">Send a new code</button>
            </div>
          </form>
        )}

        {isRegister && step === "password" && (
          <form className="mt-7 space-y-4" onSubmit={finishRegistration}>
            <label className="block text-sm font-medium text-slate-200">
              Password
              <input
                type="password"
                autoComplete="new-password"
                required
                minLength={12}
                maxLength={72}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                className="mt-2 min-h-11 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-white placeholder:text-slate-500"
              />
              <span className="mt-1 block text-xs text-slate-500">Use at least 12 characters.</span>
            </label>
            <label className="block text-sm font-medium text-slate-200">
              Confirm password
              <input
                type="password"
                autoComplete="new-password"
                required
                minLength={12}
                maxLength={72}
                value={confirmPassword}
                onChange={(event) => setConfirmPassword(event.target.value)}
                className="mt-2 min-h-11 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 text-white placeholder:text-slate-500"
              />
            </label>
            {error && <p role="alert" className="rounded-lg border border-rose-900/70 bg-rose-950/40 p-3 text-sm text-rose-200">{error}</p>}
            <button type="submit" disabled={submitting} className="min-h-11 w-full rounded-lg bg-sky-400 px-4 font-semibold text-slate-950 transition hover:bg-sky-300 disabled:cursor-not-allowed disabled:opacity-60">
              {submitting ? "Creating your account…" : "Create account"}
            </button>
            <button type="button" onClick={() => { setStep("code"); setError(null); }} className="w-full text-sm text-slate-400 hover:text-white">
              Back to email code
            </button>
          </form>
        )}

        <p className="mt-6 text-center text-sm text-slate-400">
          {isRegister ? "Already have an account? " : "New to AI Job Hunter? "}
          <Link className="font-medium text-sky-300 hover:text-sky-200" href={isRegister ? "/login" : "/register"}>
            {isRegister ? "Sign in" : "Create an account"}
          </Link>
        </p>
      </section>
    </main>
  );
}
