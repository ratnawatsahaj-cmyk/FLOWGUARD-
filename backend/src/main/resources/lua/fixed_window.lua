-- Atomic Fixed Window Counter Rate Limiter
-- KEYS[1] = window bucket key
-- ARGV[1] = max requests
-- ARGV[2] = window TTL in seconds
-- ARGV[3] = seconds remaining in current window
local key = KEYS[1]
local limit = tonumber(ARGV[1])
local ttlSec = tonumber(ARGV[2])
local resetSec = tonumber(ARGV[3])

local current = tonumber(redis.call('INCR', key))
if current == 1 then
    redis.call('EXPIRE', key, ttlSec)
end

if current <= limit then
    return { 1, limit - current, resetSec, 0 }
else
    return { 0, 0, resetSec, resetSec }
end
