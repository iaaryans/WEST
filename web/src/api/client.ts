// Base fetch wrapper for the WEST Go backend.
// Browsers cannot call YouTube Music InnerTube directly (CORS + IP-bound
// googlevideo URLs), so every request goes through the backend proxy.

function resolveBase(): string {
  const fromEnv = import.meta.env.VITE_API_BASE as string | undefined
  if (fromEnv) return fromEnv.replace(/\/+$/, '')
  // In dev the Vite server and the Go backend run on separate ports.
  if (import.meta.env.DEV) return 'http://localhost:8000'
  // Production behind one reverse proxy: same origin.
  return `${window.location.protocol}//${window.location.host}`
}

export const API_BASE = resolveBase()

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string
  ) {
    super(message)
  }
}

export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  let res: Response
  try {
    res = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers: {
        Accept: 'application/json',
        ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
        ...(init?.headers ?? {}),
      },
    })
  } catch {
    throw new ApiError(0, 'network_error', 'Cannot reach the WEST backend. Is it running?')
  }

  if (!res.ok) {
    let code = 'http_error'
    let message = `Request failed (${res.status})`
    try {
      const body = (await res.json()) as { error?: string; message?: string }
      if (body.error) code = body.error
      if (body.message) message = body.message
    } catch {
      /* non-JSON error body */
    }
    throw new ApiError(res.status, code, message)
  }

  return (await res.json()) as T
}

/** Audio stream URL proxied (with Range support) by the backend. */
export function streamUrl(videoId: string): string {
  return `${API_BASE}/api/ytm/stream?videoId=${encodeURIComponent(videoId)}`
}
