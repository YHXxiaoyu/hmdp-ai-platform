# 商家经营台（前端）

黑马点评商家端管理台，覆盖看板、订单核销、券、预约、评价和店铺设置。

## 技术栈

- Vue 3 + TypeScript
- Vite 6
- Element Plus
- Vue Router + Axios

## 启动

```bash
cd frontend-merchant
npm install
npm run dev
```

打开 <http://localhost:5173>，用商家账号登录：

```
手机号：13686869696
密码：123456
```

开发环境把 `/api` 代理到 `http://127.0.0.1:8083`，见 `vite.config.ts`。
后端需要先启动，且该账号要拥有至少一家店铺。

## 页面

| 路由 | 功能 |
|---|---|
| `/login` | 密码登录 |
| `/dashboard` | 四个经营指标 + AI 经营分析 |
| `/orders` | 本店订单、核销、退款同意/拒绝 |
| `/vouchers` | 普通券/秒杀券发布、上下架 |
| `/bookings` | 预约筛选、确认、完成、拒绝 |
| `/reviews` | 待回复评价、回复、编辑、删除 |
| `/shop` | 多店切换、开店、改资料、上传图片、营业/停业 |

## 构建

```bash
npm run build
```

产物在 `dist/`。路由使用 history 模式，用 nginx 托管时要加：

```nginx
location / {
  try_files $uri $uri/ /index.html;
}
```

并把 `/api` 反向代理到 Java 8083。
