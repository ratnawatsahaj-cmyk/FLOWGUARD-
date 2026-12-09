-- Atomic Leaky Bucket Rate Limiter
-- KEYS[1] = bucket hash key
-- ARGV[1] = queue capacity (maxRequests + burstCapacity)
-- ARGV[2] = leak rate (requests per millisecond)
-- ARGV[3] = current epoch millis
-- ARGV[4] = key TTL in milliseconds
local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local leakPerMs = tonumber(ARGV[2])
local nowMs = tonumber(ARGV[3])
local ttlMs = tonumber(ARGV[4])

local data = redis.call('HMGET', key, 'water', 'lastLeakMs')
local water = tonumber(data[1])
local lastLeakMs = tonumber(data[2])

if water == nil then
    water = 0
    lastLeakMs = nowMs
else
    local elapsed = math.max(0, nowMs - lastLeakMs)
    water = math.max(0, water - (elapsed * leakPerMs))
    lastLeakMs = nowMs
end

local allowed = 0
local retryAfterSec = 0

if (water + 1) <= capacity then
    water = water + 1
    allowed = 1
else
    local overflow = (water + 1) - capacity
    if leakPerMs > 0 then
        retryAfterSec = math.ceil((overflow / leakPerMs) / 1000)
    else
        retryAfterSec = 1
    end
end

redis.call('HSET', key, 'water', tostring(water), 'lastLeakMs', tostring(lastLeakMs))
redis.call('PEXPIRE', key, ttlMs)

local remaining = math.max(0, math.floor(capacity - water))
local resetSec = 0
if leakPerMs > 0 and water > 0 then
    resetSec = math.ceil((water / leakPerMs) / 1000)
end

return { allowed, remaining, resetSec, retryAfterSec }
