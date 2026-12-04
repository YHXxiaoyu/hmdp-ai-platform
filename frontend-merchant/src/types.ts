export interface Result<T> {
  code: number
  success: boolean
  errorMsg?: string
  data: T
  total?: number
}

export interface Shop {
  id: number
  ownerId?: number
  name: string
  typeId: number
  images?: string
  area?: string
  address?: string
  x?: number
  y?: number
  avgPrice?: number
  sold?: number
  comments?: number
  score?: number
  openHours?: string
  status?: number
}

export interface Voucher {
  id: number
  shopId: number
  title: string
  subTitle?: string
  rules?: string
  payValue: number
  actualValue: number
  type: number
  status: number
  stock?: number
  beginTime?: string
  endTime?: string
  createTime?: string
}

export interface Order {
  /** 雪花 id 后端序列化为字符串，避免 JS 精度丢失 */
  id: string
  userId: number
  voucherId: number
  voucherTitle?: string
  status: number
  createTime?: string
  payTime?: string
  useTime?: string
  refundTime?: string
}

export interface Booking {
  id: number
  shopId: number
  userId: number
  bookingDate: string
  timeSlot: string
  people: number
  contactName?: string
  contactPhone?: string
  remark?: string
  status: number
  createTime?: string
}

export interface Reply {
  id: number
  shopId: number
  commentId: number
  merchantId: number
  content: string
  commentContent?: string
  createTime?: string
}

export interface Comment {
  id: number
  userId: number
  blogId: number
  content: string
  liked?: number
  status?: boolean
  name?: string
  icon?: string
  createTime?: string
  reply?: Reply
}

export interface Stats {
  todayBookings: number
  pendingBookings: number
  pendingReplies: number
  activeVouchers: number
}

export interface DailyStat {
  day: string
  orders: number
  revenue: number
}

export interface TopVoucher {
  voucherId: number
  title: string
  orders: number
  revenue: number
}

export interface StatsOverview {
  revenue: number
  orders: number
  avgPrice: number
  redeemed: number
  refunded: number
  pendingPay: number
  bookings: number
}

export interface StatsDashboard {
  days: number
  overview: StatsOverview
  trend: DailyStat[]
  topVouchers: TopVoucher[]
}

export interface AnalysisContent {
  overview: string
  score: number
  sentiment: { positive: number; neutral: number; negative: number }
  strengths: string[]
  risks: string[]
  suggestions: string[]
}

export interface Analysis {
  degraded?: boolean
  text?: string
  content?: AnalysisContent
  stats?: Record<string, number | string>
  tokens?: { prompt: number; completion: number }
  latencyMs?: number
  messageId?: string
  skillCode?: string
  raw?: string
}

export interface ShopType {
  id: number
  name: string
}
