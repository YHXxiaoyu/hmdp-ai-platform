import type { Shop } from './types'

const TOKEN_KEY = 'merchant_token'
const SHOPS_KEY = 'merchant_shops'
const SHOP_KEY = 'merchant_shop'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function getShops(): Shop[] {
  try {
    const raw = localStorage.getItem(SHOPS_KEY)
    return raw ? (JSON.parse(raw) as Shop[]) : []
  } catch {
    return []
  }
}

export function setShops(shops: Shop[]): void {
  localStorage.setItem(SHOPS_KEY, JSON.stringify(shops))
  if (shops.length > 0) {
    const current = getShop()
    const matched = current ? shops.find((item) => item.id === current.id) : undefined
    setShop(matched ?? shops[0])
  } else {
    localStorage.removeItem(SHOP_KEY)
  }
}

export function getShop(): Shop | null {
  try {
    const raw = localStorage.getItem(SHOP_KEY)
    return raw ? (JSON.parse(raw) as Shop) : null
  } catch {
    return null
  }
}

export function setShop(shop: Shop): void {
  localStorage.setItem(SHOP_KEY, JSON.stringify(shop))
}

export function clearSession(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(SHOPS_KEY)
  localStorage.removeItem(SHOP_KEY)
}
