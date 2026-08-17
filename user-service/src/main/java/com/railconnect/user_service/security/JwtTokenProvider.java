package com.railconnect.user_service.security;

import com.railconnect.common.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.Map;

@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private final JwtSecretProvider secretProvider;

    @Value("${railconnect.jwt.access-token-ttl-ms:900000}") // 15 minutes default
    private long accessTokenTtlMs;

    @Value("${railconnect.jwt.issuer:railconnect-user-service}")
    private String issuer;

    public JwtTokenProvider(JwtSecretProvider secretProvider) {
        this.secretProvider = secretProvider;
    }

    public String generateAccessToken(String userId, String email, List<String> roles,
                                      boolean emailVerified, boolean phoneVerified, boolean mfaVerified) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + accessTokenTtlMs);

        String rolesStr = roles != null ? String.join(",", roles) : "";
        SecretKey signingKey = secretProvider.getPrimarySigningKey();
        String secretVersion = secretProvider.getCurrentSecretVersion();

        return Jwts.builder()
                .subject(userId)
                .issuer(issuer)
                .claim(SecurityConstants.CLAIM_USER_ID, userId)
                .claim(SecurityConstants.CLAIM_EMAIL, email != null ? email : "")
                .claim(SecurityConstants.CLAIM_ROLES, rolesStr)
                .claim(SecurityConstants.CLAIM_EMAIL_VERIFIED, emailVerified)
                .claim(SecurityConstants.CLAIM_PHONE_VERIFIED, phoneVerified)
                .claim(SecurityConstants.CLAIM_MFA_VERIFIED, mfaVerified)
                .claim(SecurityConstants.CLAIM_SECRET_VERSION, secretVersion)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(signingKey, Jwts.SIG.HS512)
                .compact();
    }

    public Claims extractClaims(String token) {
        Map<String, SecretKey> keys = secretProvider.getAllAcceptedKeys();
        Exception lastException = null;

        for (Map.Entry<String, SecretKey> entry : keys.entrySet()) {
            try {
                return Jwts.parser()
                        .verifyWith(entry.getValue())
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();
            } catch (Exception ex) {
                lastException = ex;
            }
        }

        if (lastException instanceof JwtException) {
            throw (JwtException) lastException;
        }
        throw new JwtException("Failed to validate JWT with any known secret", lastException);
    }

    public boolean validateToken(String token) {
        try {
            Claims claims = extractClaims(token);
            return !claims.getExpiration().before(new Date());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public String extractUserId(String token) {
        Claims claims = extractClaims(token);
        String userId = claims.get(SecurityConstants.CLAIM_USER_ID, String.class);
        return userId != null ? userId : claims.getSubject();
    }

    public String extractEmail(String token) {
        return extractClaims(token).get(SecurityConstants.CLAIM_EMAIL, String.class);
    }

    public String extractRoles(String token) {
        return extractClaims(token).get(SecurityConstants.CLAIM_ROLES, String.class);
    }

    public boolean extractMfaVerified(String token) {
        Boolean verified = extractClaims(token).get(SecurityConstants.CLAIM_MFA_VERIFIED, Boolean.class);
        return Boolean.TRUE.equals(verified);
    }

    public long getAccessTokenTtlMs() {
        return accessTokenTtlMs;
    }
}
