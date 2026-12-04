import { del, get, getPage, post, put } from './http'
import type {
  Analysis,
  Booking,
  Comment,
  Order,
  Reply,
  Shop,
  ShopType,
  Stats,
  StatsDashboard,
  Voucher,
} from '../types'

export const merchantApi = {
  login: (phone: string, password: string) =>
    post<string>('/user/login', { phone, password }),

  myShops: () => get<Shop[]>('/merchant/shop/mine'),
  createShop: (shop: Partial<Shop>) => post<number>('/merchant/shop', shop),
  updateShop: (shopId: number, shop: Partial<Shop>) =>
    put<void>(`/merchant/shop/${shopId}`, undefined, shop),
  changeShopStatus: (shopId: number, status: number) =>
    put<void>(`/merchant/shop/${shopId}/status`, { status }),

  stats: (shopId: number) => get<Stats>(`/merchant/shop/${shopId}/stats`),
  statsDashboard: (shopId: number, days = 7) =>
    get<StatsDashboard>(`/merchant/shop/${shopId}/stats/dashboard`, { days }),
  analysis: (shopId: number) =>
    get<Analysis>(`/merchant/shop/${shopId}/analysis`, undefined, {
      timeout: 120000,
    }),

  orders: (shopId: number, status?: number, current = 1) =>
    getPage<Order>(`/merchant/order/${shopId}`, { status, current }),
  redeem: (shopId: number, orderId: string | number) =>
    put<void>(`/merchant/order/${shopId}/${orderId}/redeem`),
  approveRefund: (shopId: number, orderId: string | number) =>
    put<void>(`/merchant/order/${shopId}/${orderId}/refund/approve`),
  rejectRefund: (shopId: number, orderId: string | number) =>
    put<void>(`/merchant/order/${shopId}/${orderId}/refund/reject`),

  vouchers: (shopId: number) => get<Voucher[]>(`/merchant/voucher/${shopId}`),
  createVoucher: (shopId: number, body: Partial<Voucher>) =>
    post<number>(`/merchant/voucher/${shopId}`, body),
  createSeckillVoucher: (shopId: number, body: Partial<Voucher>) =>
    post<number>(`/merchant/voucher/${shopId}/seckill`, body),
  changeVoucherStatus: (shopId: number, voucherId: number, status: number) =>
    put<void>(`/merchant/voucher/${shopId}/${voucherId}/status`, { status }),

  bookings: (shopId: number, date?: string, status?: number, current = 1) =>
    getPage<Booking>(`/merchant/booking/${shopId}`, { date, status, current }),
  changeBookingStatus: (shopId: number, bookingId: number, status: number) =>
    put<void>(`/merchant/booking/${shopId}/${bookingId}/status`, { status }),

  pendingComments: (shopId: number, current = 1) =>
    getPage<Comment>(`/merchant/reply/${shopId}/pending`, { current }),
  replies: (shopId: number, current = 1) =>
    getPage<Reply>(`/merchant/reply/${shopId}`, { current }),
  reply: (shopId: number, commentId: number, content: string) =>
    post<number>(`/merchant/reply/${shopId}`, { commentId, content }),
  aiReplyDraft: (shopId: number, commentId: number) =>
    post<{ degraded?: boolean; text?: string; content?: { reply?: string } }>(
      `/merchant/reply/${shopId}/ai-draft`,
      { commentId },
    ),
  updateReply: (shopId: number, replyId: number, content: string) =>
    put<void>(`/merchant/reply/${shopId}/${replyId}`, undefined, { content }),
  deleteReply: (shopId: number, replyId: number) =>
    del<void>(`/merchant/reply/${shopId}/${replyId}`),

  shopTypes: () => get<ShopType[]>('/shop-type/list'),

  uploadImage: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return post<string>('/upload/blog', form)
  },
}
