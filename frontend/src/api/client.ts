import type { ApiErrorPayload, ApiResponse } from '@/types/api'

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly code: string,
    public readonly status: number,
    public readonly requestId?: string,
  ) {
    super(message)
  }
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = localStorage.getItem('lost-found-token')
  const response = await fetch(`/api/v1${path}`, {
    ...init,
    headers: {
      Accept: 'application/json',
      ...(init.body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...init.headers,
    },
  })

  if (response.status === 204) return undefined as T
  const payload = (await response.json()) as ApiResponse<T> | ApiErrorPayload
  if (!response.ok || !payload.success) {
    const error = (payload as ApiErrorPayload).error
    throw new ApiError(error?.message ?? '请求失败', error?.code ?? 'UNKNOWN_ERROR', response.status, error?.requestId)
  }
  return payload.data
}
