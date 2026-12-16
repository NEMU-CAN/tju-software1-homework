import { request } from './client'
import type { Category, ItemDetail, ItemSummary, PageResult } from '@/types/api'

export interface ItemQuery {
  keyword?: string
  itemType?: 'LOST' | 'FOUND' | ''
  categoryId?: string
  page?: number
  size?: number
}

export const catalogApi = {
  categories: () => request<Category[]>('/categories'),
  items(query: ItemQuery = {}) {
    const params = new URLSearchParams()
    Object.entries(query).forEach(([key, value]) => {
      if (value !== undefined && value !== '') params.set(key, String(value))
    })
    const suffix = params.size ? `?${params}` : ''
    return request<PageResult<ItemSummary>>(`/items${suffix}`)
  },
  item(id: string) {
    return request<ItemDetail>(`/items/${id}`)
  },
}
