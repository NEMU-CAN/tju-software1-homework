import { request } from '@/api/client'
import type { AuditLog, OwnedItemDetail, PageResult, ReportDetail } from '@/types/api'

export const moderationApi = {
  reviewQueue: () => request<PageResult<OwnedItemDetail>>('/admin/items/review-queue?size=50'),
  reviewItem: (itemId: string, action: 'APPROVE' | 'REJECT', version: number, reviewNote?: string) =>
    request<OwnedItemDetail>(`/admin/items/${itemId}/review`, {
      method: 'PATCH',
      body: JSON.stringify({ action, version, reviewNote }),
    }),
  changeVisibility: (itemId: string, visibilityStatus: 'PUBLIC' | 'HIDDEN', reason: string, version: number) =>
    request<OwnedItemDetail>(`/admin/items/${itemId}/visibility`, {
      method: 'PATCH',
      body: JSON.stringify({ visibilityStatus, reason, version }),
    }),
  reports: (status = '') => request<PageResult<ReportDetail>>(`/admin/reports?size=50${status ? `&status=${status}` : ''}`),
  resolveReport: (reportId: string, status: 'RESOLVED' | 'IGNORED', action: string, resolutionNote: string) =>
    request<ReportDetail>(`/admin/reports/${reportId}/resolution`, {
      method: 'PATCH',
      body: JSON.stringify({ status, action, resolutionNote }),
    }),
  auditLogs: () => request<PageResult<AuditLog>>('/admin/audit-logs?size=50'),
  reportItem: (itemId: string, reasonCode: string, description: string) =>
    request<ReportDetail>(`/items/${itemId}/reports`, {
      method: 'POST',
      body: JSON.stringify({ reasonCode, description }),
    }),
}
