package kr.ac.kopo.gamemarket.auth;

import java.time.Duration;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import kr.ac.kopo.gamemarket.config.JwtProperties;

/**
 * JWT 발급/검증, 토큰 쿠키 생성
 */
@Component
public class JwtProvider {

	private final SecretKey key;
	private final long expirationMs;
	private final String cookieName;

	public JwtProvider(JwtProperties props) {
		this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(props.secret()));
		this.expirationMs = props.expirationMs();
		this.cookieName = props.cookieName();
	}

	// 로그인 성공 시 토큰 발급 (subject = 이메일)
	public String createToken(String email, String nickname, String role) {
		Date now = new Date();
		return Jwts.builder()
				.subject(email)
				.claim("nickname", nickname)
				.claim("role", role)
				.issuedAt(now)
				.expiration(new Date(now.getTime() + expirationMs))
				.signWith(key)
				.compact();
	}

	// 서명, 만료 검증 후 내용 반환, 유효하지 않으면 null
	public Claims parse(String token) {
		try {
			return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
		} catch (JwtException | IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * 토큰을 담은 쿠키 (Set-Cookie 헤더 값)
	 * HttpOnly: 자바스크립트에서 읽을 수 없음, SameSite=Lax: 다른 사이트에서 보낸 요청에는 안 붙음
	 * 사용: response.addHeader(HttpHeaders.SET_COOKIE, jwtProvider.createCookie(token));
	 */
	public String createCookie(String token) {
		return ResponseCookie.from(cookieName, token)
				.httpOnly(true)
				.path("/")
				.sameSite("Lax")
				.maxAge(Duration.ofMillis(expirationMs))
				.build()
				.toString();
	}

	// 토큰 쿠키 삭제 (Set-Cookie 헤더 값)
	public String clearCookie() {
		return ResponseCookie.from(cookieName, "")
				.httpOnly(true)
				.path("/")
				.sameSite("Lax")
				.maxAge(0)
				.build()
				.toString();
	}

	public long getExpirationMs() {
		return expirationMs;
	}
}
