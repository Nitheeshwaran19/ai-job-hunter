"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useCallback, useEffect, useState } from "react";

const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";
const links = [
  { href: "/", label: "Overview" },
  { href: "/dashboard", label: "Dashboard" },
  { href: "/resume", label: "Resume" },
  { href: "/profile", label: "Profile" },
  { href: "/jobs", label: "Jobs" },
  { href: "/applications", label: "Applications" },
  { href: "/settings", label: "Settings" },
];

export default function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const [connected, setConnected] = useState<boolean | null>(null);

  const checkHealth = useCallback(async () => {
    try {
      const response = await fetch(`${API_BASE_URL}/api/v1/health`, {
        cache: "no-store",
      });
      const health = await response.json();
      setConnected(
        response.ok &&
          health.status === "UP" &&
          health.backend === "UP" &&
          health.database === "UP",
      );
    } catch {
      setConnected(false);
    }
  }, []);

  useEffect(() => {
    void checkHealth();
    const timer = window.setInterval(checkHealth, 30000);
    return () => window.clearInterval(timer);
  }, [checkHealth]);

  return (
    <div className="min-h-screen bg-[radial-gradient(ellipse_at_top,_var(--tw-gradient-stops))] from-slate-800/50 via-slate-950 to-slate-950 text-slate-100">
      <header className="sticky top-0 z-20 border-b border-slate-800/90 bg-slate-950/90 backdrop-blur-xl">
        <div className="mx-auto flex max-w-7xl flex-col gap-3 px-5 py-3 sm:px-8 lg:flex-row lg:items-center lg:justify-between">
          <Link href="/" className="flex items-center gap-3">
            <span className="grid size-9 place-items-center rounded-xl bg-sky-400 font-black text-slate-950">J</span>
            <span>
              <span className="block text-sm font-bold tracking-wide text-white">AI Job Hunter</span>
              <span className="block text-xs text-slate-400">Your search, in one place</span>
            </span>
          </Link>
          <nav aria-label="Main navigation" className="flex gap-1 overflow-x-auto pb-1 lg:pb-0">
            {links.map(({ href, label }) => {
              const active =
                href === "/"
                  ? pathname === "/"
                  : pathname === href || pathname.startsWith(`${href}/`);
              return (
                <Link
                  key={href}
                  href={href}
                  aria-current={active ? "page" : undefined}
                  className={`whitespace-nowrap rounded-lg px-3 py-2 text-sm transition ${
                    active
                      ? "bg-sky-400/15 font-semibold text-sky-200"
                      : "text-slate-400 hover:bg-slate-800 hover:text-white"
                  }`}
                >
                  {label}
                </Link>
              );
            })}
          </nav>
          <div className="flex items-center gap-2 text-xs">
            <span
              className={`size-2 rounded-full ${
                connected === null
                  ? "bg-amber-400"
                  : connected
                    ? "bg-emerald-400"
                    : "bg-rose-400"
              }`}
            />
            <span className={connected ? "text-emerald-300" : "text-slate-400"}>
              {connected === null
                ? "Checking services"
                : connected
                  ? "Services connected"
                  : "Backend unavailable"}
            </span>
            <button
              type="button"
              onClick={() => void checkHealth()}
              className="ml-1 rounded-md border border-slate-700 px-2 py-1 text-slate-300 hover:bg-slate-800"
            >
              Check
            </button>
          </div>
        </div>
      </header>
      <div>{children}</div>
    </div>
  );
}
