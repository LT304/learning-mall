local lockKey = KEYS[1]
local ownerToken = ARGV[1]
local currentToken = redis.call("GET", lockKey)
if currentToken == ownerToken then
    return redis.call("DEL", lockKey)
end
return 0
