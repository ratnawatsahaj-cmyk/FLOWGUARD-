-- Atomic Token Bucket Rate Limiter (Redis Lua)
-- KEYS[1] = bucket key
-- ARGV[1] = max capacity (maxRequests + burstCapacity)
-- ARGV[2] = refill rate (tokens per millisecond)
-- ARGV[3] = current epoch millis
-- ARGV[4] = key TTL in milliseconds
local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local refillPerMs = tonumber(ARGV[2])
local nowMs = tonumber(ARGV[3])
local ttlMs = tonumber(ARGV[4])

local data = redis.call('HMGET', key, 'tokens', 'lastRefillMs')
local tokens = tonumber(data[1])
local lastRefillMs = tonumber(data[2])

if tokens == nil then
    tokens = capacity
    lastRefillMs = nowMs
else
    local elapsed = math.max(0, nowMs - lastRefillMs)
    tokens = math.min(capacity, tokens + (elapsed * refillPerMs))
    lastRefillMs = nowMs
end

local allowed = 0
local retryAfterSec = 0

if tokens >= 1 then
    tokens = tokens - 1
    allowed = 1
else
    local deficit = 1 - tokens
    if refillPerMs > 0 then
        retryAfterSec = math.ceil((deficit / refillPerMs) / 1000)
    else
        retryAfterSec = 1
    end
end

redis.call('HSET', key, 'tokens', tostring(tokens), 'lastRefillMs', tostring(lastRefillMs))
redis.call('PEXPIRE', key, ttlMs)

local remaining = math.floor(tokens)
local resetSec = 0
if refillPerMs > 0 and tokens < capacity then
    resetSec = math.ceil(((capacity - tokens) / refillPerMs) / 1000)
end

return { allowed, remaining, resetSec, retryAfterSec }
