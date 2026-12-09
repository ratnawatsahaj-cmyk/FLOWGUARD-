package io.flowguard.security;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.domain.entity.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final String DEV_DEFAULT_SECRET = "flowguard-dev-only-jwt-signing-key-change-in-production-256bit-minimum";

    private final SecretKey signingKey;
    private final long accessExpirationMs;

    public JwtService(FlowguardProperties properties, Environment env) {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("flowguard.jwt.secret must be at least 32 bytes");
        }
        if (env.acceptsProfiles(Profiles.of("production")) && DEV_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException("Production profile requires a non-default JWT_SECRET");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMs = properties.getJwt().getAccessTokenExpirationMs();
    }

    public String generateAccessToken(AppUser user) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + accessExpirationMs);
        return Jwts.builder()
                .subject(user.getEmail())
                .claim("uid", user.getUserCode())
                .claim("role", user.getRole().name())
                .claim("plan", user.getPlan().getCode())
                .issuedAt(now)
                .expiration(exp)
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getAccessExpirationMs() {
        return accessExpirationMs;
    }
}
