package com.railconnect.user_service.security;

import org.apache.commons.codec.binary.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

@Service
public class TotpService {

    private static final String HMAC_ALGORITHM = "HmacSHA1";
    private static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int DIGITS_POWER = 1000000;
    private static final int SECRET_BYTES = 20; // 160-bit key recommended for SHA1

    private final Base32 base32 = new Base32();
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${railconnect.mfa.issuer:RailConnect}")
    private String issuer;

    public String generateSecret() {
        byte[] buffer = new byte[SECRET_BYTES];
        secureRandom.nextBytes(buffer);
        return base32.encodeToString(buffer).replace("=", "");
    }

    public String getOtpAuthUrl(String secret, String accountName) {
        String encodedIssuer = URLEncoder.encode(issuer, StandardCharsets.UTF_8);
        String encodedAccount = URLEncoder.encode(accountName, StandardCharsets.UTF_8);
        return String.format("otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=6&period=30",
                encodedIssuer, encodedAccount, secret, encodedIssuer);
    }

    public boolean verifyCode(String secretBase32, String codeStr) {
        if (secretBase32 == null || codeStr == null || codeStr.isBlank()) {
            return false;
        }

        int code;
        try {
            code = Integer.parseInt(codeStr.trim());
        } catch (NumberFormatException e) {
            return false;
        }

        long currentWindow = System.currentTimeMillis() / 1000L / TIME_STEP_SECONDS;

        // Check ±1 window to allow for clock drift (current, -1 step, +1 step)
        for (int i = -1; i <= 1; i++) {
            if (generateCodeForWindow(secretBase32, currentWindow + i) == code) {
                return true;
            }
        }
        return false;
    }

    private int generateCodeForWindow(String secretBase32, long window) {
        try {
            byte[] key = base32.decode(secretBase32.toUpperCase());
            byte[] data = ByteBuffer.allocate(8).putLong(window).array();

            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(data);

            int offset = hash[hash.length - 1] & 0xF;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);

            return binary % DIGITS_POWER;
        } catch (Exception e) {
            return -1;
        }
    }
}
