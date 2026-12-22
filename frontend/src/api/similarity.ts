import { request } from '@/api/client'
import type { SimilarityResult } from '@/types/api'

export const similarityApi = {
  find: (itemId: string, limit = 5) => request<SimilarityResult>(`/items/${itemId}/similar`, {
    method: 'POST',
    body: JSON.stringify({ limit }),
  }),
}
