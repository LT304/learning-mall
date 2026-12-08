-- 只有当前持锁者才能把查库结果写入缓存。
-- 比较标记和写入缓存放在同一段脚本里，Redis 会把它们作为一次操作执行。

local lockKey = KEYS[1]
local cacheKey = KEYS[2]
local ownerToken = ARGV[1]
local cacheValue = ARGV[2]
local ttlSeconds = ARGV[3]
local currentToken = redis.call("GET", lockKey)

-- TODO：标记相同时，把 cacheValue 存到 cacheKey，过期时间使用 ttlSeconds 秒。
-- 用 Lua 的 if ... then ... end 和 Redis 的 SET ... EX。
-- 写入成功后返回 1。标记不一致或锁已过期时，沿用末尾的 return 0。
if currentToken == ownerToken then redis.call("SET",cacheKey,cacheValue,"EX",ttlSeconds)
    return 1
    end

return 0
