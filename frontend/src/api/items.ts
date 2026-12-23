import { ApiError, request } from './client'
import type { ItemDetail, ItemStatus, PageResult } from '@/types/api'

// Restricted DTO: never use it in the public catalog or persist it in browser storage.
export interface OwnedItemDetail extends ItemDetail {
  privateHints: string | null
  reviewNote: string | null
  closedReason: string | null
  activeClaimCount: number
}

export type ItemInput = Pick<OwnedItemDetail,
  'itemType' | 'title' | 'publicDescription' | 'privateHints' | 'occurredStartAt' |
  'occurredEndAt' | 'locationText' | 'locationCode' | 'contactPolicy'
> & { categoryId: string }

function mine(page = 1, status: ItemStatus | '' = '', size = 8) {
  const query = new URLSearchParams({ page: String(page), size: String(size) })
  if (status) query.set('status', status)
  return request<PageResult<OwnedItemDetail>>('/me/items?' + query, { cache: 'no-store' })
}

export const itemsApi = {
  mine,
  // The contract has no private GET by ID. Public detail omits hints and unpublished items.
  async forEdit(id: string) {
    for (let page = 1; ; page++) {
      const result = await mine(page, '', 100)
      const item = result.content.find(row => row.id === id)
      if (item) return item
      if (!result.content.length || page >= result.page.totalPages) return null
    }
  },
  create(input: ItemInput) {
    return request<OwnedItemDetail>('/items', { method: 'POST', body: JSON.stringify(input) })
  },
  update(id: string, input: ItemInput, version: number) {
    return request<OwnedItemDetail>('/items/' + encodeURIComponent(id), {
      method: 'PATCH', body: JSON.stringify({ ...input, version }),
    })
  },
  close(id: string, reason: string, version: number) {
    return request<OwnedItemDetail>('/items/' + encodeURIComponent(id) + '/close', {
      method: 'POST', body: JSON.stringify({ reason, version }),
    })
  },
}

export function isFinal(status: ItemStatus) {
  return status === 'RETURNED' || status === 'CLOSED'
}

export function itemError(error: unknown) {
  if (!(error instanceof ApiError)) return '暂时无法连接服务，请检查网络后重试。'
  if (error.status === 401) return '登录已失效，请重新登录。'
  if (error.status === 403) return '你没有权限访问或修改这条记录。'
  if (error.status === 404) return '记录不存在或当前账号无权访问。'
  if (error.code === 'VERSION_CONFLICT') return '这条记录已在其他地方更新，请重新载入后再操作。'
  if (error.code === 'INVALID_STATE_TRANSITION') return '当前状态不允许此操作，请重新载入查看最新状态。'
  return error.message
}
