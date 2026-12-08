-- Redis 释放锁练习
-- KEYS[1] 是锁键，ARGV[1] 是本次抢锁时保存的标记。
-- Redis 会把整段 Lua 脚本作为一个原子操作执行。

local lockKey = KEYS[1]
local ownerToken = ARGV[1]
local currentToken = redis.call("GET", lockKey)

-- TODO：当前值等于自己的标记时，删除这个键并返回 DEL 的结果。
-- Lua 判断相等用 ==，分支格式是 if 条件 then ... end。
-- 用 redis.call("DEL", lockKey) 删除锁键。
-- 锁已过期或属于另一个客户端时，执行末尾的 return 0。
if currentToken == ownerToken then
    return redis.call("DEL",lockKey)
    end

return 0
