local lockKey = KEYS[1]
local cacheKey = KEYS[2]
local ownerToken = ARGV[1]
local cacheValue = ARGV[2]
local ttlSeconds = ARGV[3]
local currentToken = redis.call("GET", lockKey)

if currentToken == ownerToken then
    if ARGV[4] == "NX" then
        -- 空结果只在没有缓存时写入，保留其他路径已写入的商品数据。
        if not redis.call("SET", cacheKey, cacheValue, "EX", ttlSeconds, "NX") then
            return 0
        end
    else
        redis.call("SET", cacheKey, cacheValue, "EX", ttlSeconds)
    end
    return 1
end

return 0
