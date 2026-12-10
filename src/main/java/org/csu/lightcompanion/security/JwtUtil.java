package org.csu.lightcompanion.security;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.csu.lightcompanion.config.AppProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

/**
 * 自研 JWT（HMAC-SHA256）实现：
 * 不引入第三方 JWT 库，签名、验签、过期校验全程可控，便于答辩讲解。
 * 结构：base64url(header).base64url(payload).base64url(signature)
 */
@Component
public class JwtUtil {

    private final byte[] secret;
    private final long expireMillis;
    private final ObjectMapper mapper = new ObjectMapper();

    public JwtUtil(AppProperties props) {
        this.secret = props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        this.expireMillis = props.getJwt().getExpireMinutes() * 60_000L;
    }

    /** 生成令牌，sub 为用户 ID */
    public String generate(Long userId) {
        try {
            long now = System.currentTimeMillis();
            String header = b64(mapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            String payload = b64(mapper.writeValueAsBytes(Map.of(
                    "sub", userId,
                    "iat", now / 1000,
                    "exp", (now + expireMillis) / 1000)));
            String toSign = header + "." + payload;
            return toSign + "." + b64(hmac(toSign));
        } catch (Exception e) {
            throw new IllegalStateException("生成 JWT 失败", e);
        }
    }

    /** 校验签名与有效期，合法返回用户 ID，否则返回 null */
    public Long parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }
            String expected = b64(hmac(parts[0] + "." + parts[1]));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            Map<String, Object> claims = mapper.readValue(unb64(parts[1]), new TypeReference<>() {
            });
            long exp = ((Number) claims.get("exp")).longValue();
            if (System.currentTimeMillis() / 1000 > exp) {
                return null;
            }
            return ((Number) claims.get("sub")).longValue();
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] hmac(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private String b64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private byte[] unb64(String s) {
        return Base64.getUrlDecoder().decode(s);
    }
}
