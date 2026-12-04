import { get, getPage, post, put } from './http'
import type {
  AiSearchResult,
  AiSkillResult,
  AiTask,
  Blog,
  Booking,
  Comment,
  FollowCounts,
  Notice,
  Order,
  Payment,
  ScrollResult,
  Shop,
  ShopType,
  UnreadCount,
  UserInfo,
  UserProfile,
  Voucher,
} from '../types'

export const userApi = {
  // 登录 / 注册
  sendCode: (phone: string) => post<void>('/user/code', undefined, { phone }),
  loginCode: (phone: string, code: string) =>
    post<string>('/user/login', { phone, code }),
  loginPassword: (phone: string, password: string) =>
    post<string>('/user/login', { phone, password }),
  register: (phone: string, code: string, password: string) =>
    post<string>('/user/register', { phone, code, password }),
  me: () => get<UserInfo>('/user/me'),
  userInfo: (id: number | string) => get<UserProfile>(`/user/info/${id}`),
  updateProfile: (body: {
    nickName?: string
    icon?: string
    city?: string
    introduce?: string
    gender?: boolean
    birthday?: string
  }) => put<UserInfo>('/user/me', undefined, body),

  /** 我名下的店铺：有值才在「我的」里显示商家中心 */
  myShops: () => get<Shop[]>('/merchant/shop/mine'),

  // 首页 / 店铺
  shopTypes: () => get<ShopType[]>('/shop-type/list'),
  hotBlogs: (current = 1) => get<Blog[]>('/blog/hot', { current }),
  shopsByName: (name: string, current = 1) =>
    get<Shop[]>('/shop/of/name', { name, current }),
  shopsByType: (
    typeId: number | string,
    current = 1,
    x?: number,
    y?: number,
    sort = 'default',
    radius?: number,
  ) => get<Shop[]>('/shop/of/type', { typeId, current, x, y, sort, radius }),
  /** 附近地图：一次拿一批带坐标和距离的店铺 */
  nearbyMap: (typeId: number | string, x?: number, y?: number, radius = 5000) =>
    get<Shop[]>('/shop/nearby-map', { typeId, x, y, radius }),
  shop: (id: number | string) => get<Shop>(`/shop/${id}`),
  aiSearch: (q: string) =>
    get<AiSearchResult>('/shop/ai-search', { q }, { timeout: 60000 }),
  vouchers: (shopId: number | string) =>
    get<Voucher[]>(`/voucher/list/${shopId}`),

  // 笔记
  blog: (id: number | string) => get<Blog>(`/blog/${id}`),
  likeBlog: (id: number | string) => put<void>(`/blog/like/${id}`),
  comments: (blogId: number | string) =>
    get<Comment[]>(`/blog-comments/list/${blogId}`),
  addComment: (blogId: number | string, content: string) =>
    post<number>('/blog-comments', { blogId, content }),
  myBlogs: (current = 1) => get<Blog[]>('/blog/of/me', { current }),
  saveBlog: (body: Partial<Blog>) => post<number>('/blog', body),
  uploadImage: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return post<string>('/upload/blog', form)
  },

  // 秒杀 / 订单 / 支付 / 退款
  seckill: (voucherId: number | string) =>
    post<string>(`/voucher-order/seckill/${voucherId}`),
  myOrders: (current = 1) =>
    getPage<Order>('/voucher-order/mine', { current }),
  order: (id: number | string) => get<Order>(`/voucher-order/${id}`),
  createPayment: (orderId: number | string) =>
    post<Payment>('/payment', { orderId }),
  mockPay: (paymentNo: string) =>
    post<Payment>(`/payment/${paymentNo}/mock-pay`),
  refund: (orderId: number | string) =>
    put<void>(`/voucher-order/${orderId}/refund`),

  // 预约
  createBooking: (body: {
    shopId: number | string
    bookingDate: string
    timeSlot: string
    people: number
    contactName: string
    contactPhone: string
    remark?: string
  }) => post<number>('/booking', body),
  myBookings: (current = 1) => getPage<Booking>('/booking/mine', { current }),
  cancelBooking: (id: number | string) => put<void>(`/booking/${id}/cancel`),

  // 关注 / 粉丝
  follow: (id: number | string, isFollow: boolean) =>
    put<void>(`/follow/${id}/${isFollow}`),
  isFollow: (id: number | string) => get<boolean>(`/follow/or/not/${id}`),
  followCounts: (id: number | string) =>
    get<FollowCounts>(`/follow/counts/${id}`),
  followList: (id: number | string, type: 'following' | 'followers', current = 1) =>
    get<UserInfo[]>(`/follow/list/${id}`, { type, current }),
  followFeed: (lastId: number, offset = 0) =>
    get<ScrollResult>('/blog/of/follow', { lastId, offset }),

  // 消息中心
  notices: (current = 1, type?: string) =>
    getPage<Notice>('/notice/list', { current, type }),
  unread: () => get<UnreadCount>('/notice/unread-count'),
  markRead: (id: number) => put<void>(`/notice/${id}/read`),
  markAllRead: () => put<void>('/notice/read-all'),

  // AI
  aiSummary: (blogId: number | string) =>
    get<AiSkillResult>(`/ai/summary/${blogId}`, undefined, {
      timeout: 120000,
    }),
  aiGenerate: (shopId: number | string, keywords: string[], tone: string) =>
    post<number>('/ai/blog-generate', { shopId, keywords, tone }),
  aiTask: (id: number | string) => get<AiTask>(`/ai/task/${id}`),
  aiHistory: (threadId: string) =>
    get<Array<Record<string, unknown>>>(
      `/ai/chat/history/${encodeURIComponent(threadId)}`,
    ),
}
