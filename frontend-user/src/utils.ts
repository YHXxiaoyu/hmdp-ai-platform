/** 图片字段可能是完整 URL、/imgs/... 或相对路径 */
export function assetUrl(path?: string): string {
  if (!path) return ''
  if (path.startsWith('http')) return path
  // 本地自带的演示图直接走站点根路径，不经过 nginx 的 /imgs
  if (path.startsWith('/seed')) return path
  if (path.startsWith('/imgs')) return path
  return `/imgs/${path.replace(/^\//, '')}`
}

export function firstImage(images?: string): string {
  if (!images) return ''
  return assetUrl(images.split(',')[0].trim())
}

export function formatTime(value?: string): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

/** 老数据里的正文带 <br>，直接插值会原样显示；这里转成换行并去掉标签 */
export function plainContent(value?: string): string {
  return (value || '')
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<[^>]+>/g, '')
}

export const orderStatus: Record<
  number,
  { text: string; type: 'success' | 'info' | 'warning' | 'danger' | 'primary' }
> = {
  1: { text: '未支付', type: 'warning' },
  2: { text: '已支付', type: 'primary' },
  3: { text: '已核销', type: 'success' },
  4: { text: '已取消', type: 'info' },
  5: { text: '退款中', type: 'warning' },
  6: { text: '已退款', type: 'danger' },
}
