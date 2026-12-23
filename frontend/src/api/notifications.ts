import { request } from './client'
import type { NotificationPage } from '@/types/api'

export interface NotificationQuery {
  unreadOnly?: boolean
  page?: number
  size?: number
}

export const notificationsApi = {
  list(query: NotificationQuery = {}) {
    const params = new URLSearchParams()
    if (query.unreadOnly) params.set('unreadOnly', 'true')
    if (query.page) params.set('page', String(query.page))
    if (query.size) params.set('size', String(query.size))
    const suffix = params.size ? `?${params}` : ''
    return request<NotificationPage>(`/notifications${suffix}`)
  },

  markRead(notificationId: string) {
    return request<void>(`/notifications/${notificationId}/read`, { method: 'PATCH' })
  },
}
