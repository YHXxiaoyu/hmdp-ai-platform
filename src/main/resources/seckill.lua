-- 秒杀预扣：库存校验 + 限购校验 + 扣减 + 写发件箱
--
-- 为什么写发件箱而不是直接发 MQ：
-- Lua 只能在 Redis 里执行，发不了 RabbitMQ 消息。
-- 如果「扣库存」和「发消息」分成两步，中间进程崩溃就会丢单。
-- 把消息原子地写进 Redis 列表，再由 relay 线程负责投递，
-- 就从「扣库存 + 投递」的跨系统问题，变成了「扣库存 + 记账」的本地问题。
--
-- 注意：订单 id 是 timestamp << 32（约 6.9e17），超过 2^53，
-- cjson 直接编码数字会丢精度，所以全部按字符串传。

local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]
local messageId = ARGV[4]
local traceId = ARGV[5] or ''
local stockKey = 'seckill:stock:' .. voucherId
local orderKey = 'seckill:order:' .. voucherId

local stock = tonumber(redis.call('get', stockKey))
if stock == nil or stock <= 0 then
    return 1
end

if redis.call('sismember', orderKey, userId) == 1 then
    return 2
end

redis.call('incrby', stockKey, -1)
redis.call('sadd', orderKey, userId)

local msg = cjson.encode({
    messageId = messageId,
    orderId = orderId,
    userId = userId,
    voucherId = voucherId,
    createTime = tostring(redis.call('time')[1] * 1000),
    traceId = traceId
})
redis.call('lpush', 'seckill:outbox', msg)

return 0