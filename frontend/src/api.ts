import type { AccuracyReport, CategoryRate, ReconciliationResult, Summary } from './types'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

async function problemDetail(response: Response): Promise<string> {
  try {
    const body = (await response.json()) as { detail?: unknown }
    if (typeof body.detail === 'string') {
      return body.detail
    }
  } catch {
    // Not JSON (for example a proxy error page): fall through to the generic message.
  }
  return `Request failed (HTTP ${response.status})`
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: { Accept: 'application/json', ...init?.headers },
  })
  if (!response.ok) {
    throw new ApiError(response.status, await problemDetail(response))
  }
  return (await response.json()) as T
}

export const api = {
  summary: () => request<Summary>('/api/summary'),
  categories: () => request<CategoryRate[]>('/api/categories'),
  accuracy: () => request<AccuracyReport>('/api/accuracy'),
  reconcile: () => request<ReconciliationResult>('/api/reconcile', { method: 'POST' }),
}

export function describeError(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  if (error instanceof TypeError) {
    return 'Cannot reach the API. Is the backend running on port 8080?'
  }
  return error instanceof Error ? error.message : 'Unexpected error'
}