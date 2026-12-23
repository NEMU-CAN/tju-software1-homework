import { request } from './client'
import type { ClaimAction, ClaimDetail, ClaimStatus, PageResult } from '@/types/api'

export interface ClaimListQuery {
  status?: ClaimStatus | ''
  scope?: 'submitted' | 'received'
  page?: number
  size?: number
}

export interface ClaimDecisionPayload {
  action: ClaimAction
  decisionNote?: string
  version: number
}

function toQuery(params: Record<string, string | number | undefined>) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== '') search.set(key, String(value))
  })
  return search.size ? `?${search}` : ''
}

export const claimsApi = {
  apply(itemId: string, payload: { proofNote: string }) {
    return request<ClaimDetail>(`/items/${itemId}/claims`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  listMine(query: ClaimListQuery = {}) {
    return request<PageResult<ClaimDetail>>(`/me/claims${toQuery({
      status: query.status,
      scope: query.scope,
      page: query.page,
      size: query.size,
    })}`)
  },

  listForItem(itemId: string, query: { page?: number; size?: number } = {}) {
    return request<PageResult<ClaimDetail>>(`/items/${itemId}/claims${toQuery({
      page: query.page,
      size: query.size,
    })}`)
  },

  decide(claimId: string, payload: ClaimDecisionPayload) {
    return request<ClaimDetail>(`/claims/${claimId}/decision`, {
      method: 'PATCH',
      body: JSON.stringify(payload),
    })
  },

  supplement(claimId: string, payload: { supplementNote: string; version: number }) {
    return request<ClaimDetail>(`/claims/${claimId}/supplement`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },

  withdraw(claimId: string, payload: { note?: string; version: number }) {
    return request<ClaimDetail>(`/claims/${claimId}/withdraw`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
}
