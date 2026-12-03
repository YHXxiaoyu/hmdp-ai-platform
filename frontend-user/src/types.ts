export interface Result<T> {
  code: number
  success: boolean
  errorMsg?: string
  data: T
  total?: number
}

export interface ShopType {
  id: number
  name: string
  icon?: string
}

export interface Shop {
  id: number
  name: string
  typeId: number
  images?: string
  area?: string
  address?: string
  avgPrice?: number
  score?: number
  sold?: number
  comments?: number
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
}

export interface Blog {
  id: number
  shopId: number
  userId: number
  title: string
  content: string
  images?: string
  liked?: number
  comments?: number
  isLike?: boolean
  name?: string
  icon?: string
  createTime?: string
}

export interface Reply {
  id: number
  content: string
  merchantId: number
}

export interface Comment {
  id: number
  userId: number
  blogId: number
  content: string
  liked?: number
  name?: string
  icon?: string
  createTime?: string
  reply?: Reply
}

export interface Order {
  /** 雪花 id，后端序列化为字符串 */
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

export interface Payment {
  paymentNo: string
  orderId: number | string
  amount: number
  channel: string
  status: string
  prepayUrl?: string
  payTime?: string
}

export interface Notice {
  id: number
  userId: number
  type: string
  title: string
  content: string
  bizType?: string
  bizId?: number
  shopId?: number
  isRead: boolean
  readTime?: string
  createTime?: string
}

export interface UnreadCount {
  total: number
  reply: number
  booking: number
  order: number
}

export interface AiSkillResult {
  messageId?: string
  skillCode?: string
  content?: Record<string, unknown>
  raw?: string
  text?: string
  degraded?: boolean
  tokens?: { prompt: number; completion: number }
  latencyMs?: number
  error?: string
}

export interface AiTask {
  id: number
  userId: number
  skillCode: string
  status: number
  resultText?: string
  errorMsg?: string
}

export interface UserInfo {
  id: number
  nickName: string
  icon?: string
}
