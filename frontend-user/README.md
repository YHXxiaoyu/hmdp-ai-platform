# 用户端（黑马点评 H5 重构）

原「黑马点评」用户端页面，从 Vue 2 + Element UI 静态多页重构为
Vue 3 + TypeScript + Vite + Element Plus。

## 启动

```bash
cd frontend-user
npm install
npm run dev
```

打开 <http://localhost:5174>。

开发代理：

- `/api` → `http://127.0.0.1:8083`（Java）
- `/imgs` → `http://127.0.0.1:8084`（老 H5 的 nginx 图片目录）

演示账号：`13686869696 / 123456`

## 页面

| 路由 | 功能 |
|---|---|
| `/` | 首页：分类、热门探店 |
| `/shops` | 店铺列表 / 搜索 |
| `/shop/:id` | 店铺详情、秒杀券 |
| `/pay/:orderId` | 收银台（模拟支付） |
| `/orders` | 我的订单、申请退款 |
| `/notices` | 站内信、未读数、已读 |
| `/blog/:id` | 笔记详情、点赞、评价、AI 摘要 |
| `/blog/edit` | 写笔记、上传图片、AI 生成 |
| `/ai` | AI 客服（SSE 流式） |
| `/profile` | 个人中心、我的笔记 |

## 和原页面的对应

| 原页面 | 新路由 |
|---|---|
| `index.html` | `/` |
| `shop-list.html` | `/shops` |
| `shop-detail.html` | `/shop/:id` |
| `blog-detail.html` | `/blog/:id` |
| `blog-edit.html` | `/blog/edit` |
| `login.html` / `login2.html` | `/login`（验证码 / 密码 / 注册） |
| `info*.html` | `/profile` |
| 新增 | `/pay/:orderId`、`/orders`、`/notices`、`/ai` |

## 构建

```bash
npm run build
```

产物在 `dist/`，history 模式部署时 nginx 需要 `try_files $uri $uri/ /index.html`。
