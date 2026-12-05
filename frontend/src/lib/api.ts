export const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080";

interface CsrfResponse {
  token: string;
  headerName: string;
}

export async function apiFetch(input: string | URL, init: RequestInit = {}): Promise<Response> {
  const method = (init.method ?? "GET").toUpperCase();
  const headers = new Headers(init.headers);
  if (!["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) {
    const csrfResponse = await fetch(`${API_BASE_URL}/api/v1/auth/csrf`, {
      cache: "no-store",
      credentials: "include",
    });
    if (!csrfResponse.ok) throw new Error("Could not start a secure request. Please try again.");
    const csrf = (await csrfResponse.json()) as CsrfResponse;
    headers.set(csrf.headerName, csrf.token);
  }
  return fetch(input, {
    ...init,
    headers,
    credentials: "include",
  });
}
