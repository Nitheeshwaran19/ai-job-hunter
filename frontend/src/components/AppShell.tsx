"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useAuth } from "./AuthProvider";
import { useTheme } from "./ThemeProvider";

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
  const router = useRouter();
  const { account, loading, signOut } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const [signOutError, setSignOutError] = useState<string | null>(null);
  const authRoute = pathname === "/login" || pathname === "/register";
  const themeToggle = (
    <button
      type="button"
      onClick={toggleTheme}
      aria-label={`Switch to ${theme === "light" ? "dark" : "light"} mode`}
      aria-pressed={theme === "dark"}
      className="rounded-md border border-slate-700 px-3 py-2 text-sm font-medium text-slate-300 transition hover:border-slate-600 hover:bg-slate-900 hover:text-white"
    >
      {theme === "light" ? "Dark mode" : "Light mode"}
    </button>
  );

  useEffect(() => {
    if (!loading && !account && !authRoute) router.replace("/login");
    if (!loading && account && authRoute) router.replace("/");
  }, [account, authRoute, loading, router]);

  if (authRoute) {
    return (
      <>
        <div className="fixed right-4 top-4 z-30">{themeToggle}</div>
        {children}
      </>
    );
  }
  if (loading || !account) {
    return (
      <main className="grid min-h-screen place-items-center bg-slate-950 px-5 text-sm text-slate-400" role="status">
        Loading your career workspace…
      </main>
    );
  }

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <header className="sticky top-0 z-20 border-b border-slate-800 bg-slate-950/95 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-col gap-3 px-5 py-3 sm:px-8 lg:flex-row lg:items-center lg:justify-between">
          <Link href="/" className="flex items-center gap-3">
            <span className="grid size-9 place-items-center rounded-lg border border-sky-400/30 bg-sky-400/10 font-semibold text-sky-300">J</span>
            <span>
              <span className="block text-sm font-semibold tracking-wide text-white">AI Job Hunter</span>
              <span className="block text-xs text-slate-400">Career workspace</span>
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
                  className={`whitespace-nowrap rounded-md px-3 py-2 text-sm transition ${
                    active
                      ? "bg-slate-800 font-medium text-white"
                      : "text-slate-400 hover:bg-slate-900 hover:text-slate-100"
                  }`}
                >
                  {label}
                </Link>
              );
            })}
          </nav>
          <div className="flex items-center justify-between gap-3 border-t border-slate-800 pt-3 lg:border-0 lg:pt-0">
            <span className="max-w-40 truncate text-xs text-slate-400" title={account.email}>{account.fullName}</span>
            {themeToggle}
            <button
              type="button"
              onClick={async () => {
                setSignOutError(null);
                try {
                  await signOut();
                  router.replace("/login");
                } catch (cause) {
                  setSignOutError(cause instanceof Error ? cause.message : "Could not sign out.");
                }
              }}
              className="rounded-md border border-slate-700 px-3 py-2 text-sm font-medium text-slate-300 transition hover:border-slate-600 hover:bg-slate-900 hover:text-white"
            >
              Sign out
            </button>
          </div>
        </div>
      </header>
      {signOutError && <p role="alert" className="mx-auto max-w-7xl px-5 pt-3 text-sm text-rose-300 sm:px-8">{signOutError}</p>}
      <div>{children}</div>
    </div>
  );
}
