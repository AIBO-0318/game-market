package kr.ac.kopo.gamemarket.auth;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.ac.kopo.gamemarket.config.JwtProperties;

/**
 * 요청마다 JWT를 꺼내 검증하고, 유효하면 로그인 상태로 등록
 * 토큰 위치: 1) Authorization: Bearer 헤더  2) ACCESS_TOKEN 쿠키 (Thymeleaf 화면용)
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private final JwtProvider jwtProvider;
	private final String cookieName;

	public JwtAuthenticationFilter(JwtProvider jwtProvider, JwtProperties props) {
		this.jwtProvider = jwtProvider;
		this.cookieName = props.cookieName();
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {

		String token = resolveToken(request);
		if (token != null) {
			Claims claims = jwtProvider.parse(token);
			if (claims != null) {
				String role = claims.get("role", String.class);
				LoginMember loginMember = new LoginMember(
						claims.getSubject(), claims.get("nickname", String.class), role);
				var auth = new UsernamePasswordAuthenticationToken(
						loginMember, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
				SecurityContextHolder.getContext().setAuthentication(auth);
			}
		}
		chain.doFilter(request, response);
	}

	// 403/404 같은 오류 화면에서도 상단 메뉴에 로그인 상태가 보이도록 오류 처리 요청도 검사
	@Override
	protected boolean shouldNotFilterErrorDispatch() {
		return false;
	}

	private String resolveToken(HttpServletRequest request) {
		String header = request.getHeader("Authorization");
		if (header != null && header.startsWith("Bearer ")) {
			return header.substring(7);
		}
		if (request.getCookies() != null) {
			for (Cookie c : request.getCookies()) {
				if (cookieName.equals(c.getName())) {
					return c.getValue();
				}
			}
		}
		return null;
	}
}
