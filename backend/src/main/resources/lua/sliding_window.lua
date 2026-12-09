-- Atomic Sliding Window Log Rate Limiter using Redis ZSET
-- KEYS[1] = zset key
-- ARGV[1] = max requests
-- ARGV[2] = window size in milliseconds
-- ARGV[3] = current epoch millis
-- ARGV[4] = unique member id
local key = KEYS[1]
local limit = tonumber(ARGV[1])
local windowMs = tonumber(ARGV[2])
local nowMs = tonumber(ARGV[3])
local member = ARGV[4]

local cutoff = nowMs - windowMs
redis.call('ZREMRANGEBYSCORE', key, '-inf', cutoff)
local count = tonumber(redis.call('ZCARD', key))

local allowed = 0
local remaining = 0
local retryAfterSec = 0
local resetSec = math.ceil(windowMs / 1000)

if count < limit then
    redis.call('ZADD', key, nowMs, member)
    allowed = 1
    remaining = limit - count - 1
else
    local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
    if oldest[2] ~= nil then
        local oldestTs = tonumber(oldest[2])
        local waitMs = math.max(1000, (oldestTs + windowMs) - nowMs)
        retryAfterSec = math.ceil(waitMs / 1000)
        resetSec = retryAfterSec
    else
        retryAfterSec = math.ceil(windowMs / 1000)
    end
end

redis.call('PEXPIRE', key, windowMs)
return { allowed, remaining, resetSec, retryAfterSec }
