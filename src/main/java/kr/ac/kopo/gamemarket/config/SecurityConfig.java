package kr.ac.kopo.gamemarket.config;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.http.HttpServletResponse;
import kr.ac.kopo.gamemarket.auth.JwtAuthenticationFilter;
import kr.ac.kopo.gamemarket.member.MemberRepository;

/**
 * 보안 설정: 세션 대신 JWT(쿠키 또는 Authorization 헤더)로 인증
 */
@Configuration
public class SecurityConfig {

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
			JwtProperties jwtProperties) throws Exception {
		http
			.csrf(csrf -> csrf.disable())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			.authorizeHttpRequests(auth -> auth
				// 누구나 접근 가능
				.requestMatchers("/", "/error", "/css/**", "/js/**", "/images/**").permitAll()
				.requestMatchers("/login", "/signup", "/api/auth/**").permitAll()
				.requestMatchers("/search/**", "/games/**").permitAll()
				// 데이터 수집 등 관리 기능은 관리자만
				.requestMatchers("/admin/**").hasRole("ADMIN")
				// 관심 소재, 조회 이력 등 개인 기능은 로그인 필요
				.anyRequest().authenticated())
			// 비로그인 접근 시: API는 401, 화면은 로그인 페이지로 (로그인 후 원래 페이지로 복귀)
			.exceptionHandling(e -> e.authenticationEntryPoint((request, response, ex) -> {
				String uri = request.getRequestURI();
				if (uri.startsWith("/api/")) {
					response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
				} else {
					response.sendRedirect("/login?redirect=" + URLEncoder.encode(uri, StandardCharsets.UTF_8));
				}
			}))
			// 로그아웃: 토큰 쿠키 삭제 후 메인으로
			.logout(logout -> logout
				.logoutUrl("/logout")
				.deleteCookies(jwtProperties.cookieName())
				.logoutSuccessUrl("/"))
			.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	// 이메일로 회원 조회 (Boot가 기본 임시계정을 만들지 않게 하는 역할도 함)
	@Bean
	public UserDetailsService userDetailsService(MemberRepository memberRepository) {
		return email -> memberRepository.findByEmail(email)
				.map(m -> User.withUsername(m.getEmail())
						.password(m.getPassword())
						.roles(m.getRole().name())
						.build())
				.orElseThrow(() -> new UsernameNotFoundException(email));
	}
}
