export interface ApiResponse<T> {
  success: true
  data: T
}

export interface ApiErrorPayload {
  success: false
  error: {
    code: string
    message: string
    fieldErrors?: Array<{ field: string; message: string }>
    requestId: string
  }
}

export interface PageMeta {
  number: number
  size: number
  totalElements: number
  totalPages: number
}

export interface PageResult<T> {
  content: T[]
  page: PageMeta
}

export interface Category {
  id: string
  code: string
  name: string
  icon: string | null
  sortOrder: number
  enabled: boolean
}

export interface UserSummary {
  id: string
  displayName: string
  avatarUrl: string | null
}

export type ItemType = 'LOST' | 'FOUND'
export type ItemStatus = 'PENDING_REVIEW' | 'REJECTED' | 'OPEN' | 'MATCHING' | 'RETURNED' | 'CLOSED'

export interface ItemSummary {
  id: string
  itemType: ItemType
  category: Category
  title: string
  publicDescription: string
  occurredStartAt: string
  occurredEndAt: string
  locationText: string
  locationCode: string | null
  contactPolicy: 'PLATFORM_ONLY' | 'AFTER_APPROVAL'
  status: ItemStatus
  visibilityStatus: 'PUBLIC' | 'HIDDEN'
  owner: UserSummary
  coverImageUrl: string | null
  createdAt: string
  updatedAt: string
  version: number
}

export interface ItemDetail extends ItemSummary {
  images: Array<{ id: string; url: string; thumbnailUrl: string | null }>
  claimable: boolean
  claimDisabledReason: string | null
}

export interface OwnedItemDetail extends ItemDetail {
  privateHints: string | null
  reviewNote: string | null
  closedReason: string | null
  activeClaimCount: number
}

export interface SimilarityFactor {
  type: 'CATEGORY' | 'KEYWORD' | 'LOCATION' | 'TIME'
  description: string
  contribution: number
}

export interface SimilarityResult {
  sourceItemId: string
  mode: 'LOCAL_BASELINE' | 'EXTERNAL_AI'
  degraded: boolean
  degradedReason: string | null
  disclaimer: string
  candidates: Array<{
    item: ItemSummary
    score: number
    level: 'HIGH' | 'MEDIUM' | 'LOW'
    factors: SimilarityFactor[]
  }>
}

export interface ReportDetail {
  id: string
  itemId: string
  reporter: UserSummary
  reasonCode: string
  description: string
  status: 'PENDING' | 'RESOLVED' | 'IGNORED'
  handler: UserSummary | null
  resolutionAction: string | null
  resolutionNote: string | null
  createdAt: string
  resolvedAt: string | null
}

export interface AuditLog {
  id: string
  actor: UserSummary
  action: string
  targetType: string
  targetId: string
  summary: string
  metadata: Record<string, unknown>
  createdAt: string
}

export interface UserProfile extends UserSummary {
  account: string
  role: 'USER' | 'ADMIN'
  status: 'ACTIVE' | 'DISABLED'
  createdAt: string
}

export interface LoginResult {
  accessToken: string
  tokenType: 'Bearer'
  expiresIn: number
  user: UserProfile
}

export type ClaimStatus = 'PENDING' | 'NEED_MORE_INFO' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN'

export type ClaimAction = 'REQUEST_MORE_INFO' | 'APPROVE' | 'REJECT'

export interface ClaimDetail {
  id: string
  item: ItemSummary
  applicant: UserSummary
  proofNote: string
  supplementNote?: string | null
  status: ClaimStatus
  handler?: UserSummary | null
  decisionNote?: string | null
  handledAt?: string | null
  version: number
  createdAt: string
  updatedAt: string
}

export type NotificationTargetType = 'ITEM' | 'CLAIM' | 'REPORT'

export interface NotificationItem {
  id: string
  type: string
  title: string
  content: string
  targetType: NotificationTargetType
  targetId: string
  isRead: boolean
  createdAt: string
}

export interface NotificationPage {
  content: NotificationItem[]
  unreadCount: number
  page: PageMeta
}
