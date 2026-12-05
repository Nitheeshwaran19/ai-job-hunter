"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { API_BASE_URL, apiFetch } from "../lib/api";

export interface Account {
  id: number;
  email: string;
  fullName: string;
}

interface AuthContextValue {
  account: Account | null;
  loading: boolean;
  refreshAccount: () => Promise<Account | null>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshAccount = useCallback(async () => {
    const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/me`, { cache: "no-store" });
    if (!response.ok) {
      setAccount(null);
      return null;
    }
    const currentAccount = (await response.json()) as Account;
    setAccount(currentAccount);
    return currentAccount;
  }, []);

  useEffect(() => {
    void refreshAccount()
      .catch(() => setAccount(null))
      .finally(() => setLoading(false));
  }, [refreshAccount]);

  const signOut = useCallback(async () => {
    const response = await apiFetch(`${API_BASE_URL}/api/v1/auth/logout`, { method: "POST" });
    if (!response.ok) throw new Error("Could not sign out. Please try again.");
    setAccount(null);
  }, []);

  const value = useMemo(
    () => ({ account, loading, refreshAccount, signOut }),
    [account, loading, refreshAccount, signOut],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within AuthProvider.");
  return context;
}
