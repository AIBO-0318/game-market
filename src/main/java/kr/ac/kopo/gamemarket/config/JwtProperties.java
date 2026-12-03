package kr.ac.kopo.gamemarket.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml / application-secret.yml 의 jwt.* 설정값
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
		String secret,       // Base64 인코딩된 서명 키
		long expirationMs,   // 토큰 유효시간(ms)
		String cookieName    // 토큰을 담을 쿠키 이름
) {
}
