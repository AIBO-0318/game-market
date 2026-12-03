package kr.ac.kopo.gamemarket.member;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import kr.ac.kopo.gamemarket.auth.JwtProvider;
import kr.ac.kopo.gamemarket.auth.LoginMember;

/**
 * JSON 로그인 API (Postman 등으로 JWT 발급, 사용 시연용)
 *
 * 1) POST /api/auth/login  {"email":"...", "password":"..."}  → accessToken 발급
 * 2) GET  /api/me  헤더 Authorization: Bearer {accessToken}   → 내 정보
 */

@RestController
public class AuthApiController {

	@Autowired
	private MemberService memberService;

	@Autowired
	private JwtProvider jwtProvider;

	@PostMapping("/api/auth/login")
	public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginForm form) {
		String token = memberService.login(form);
		if (token == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(Map.of("message", "이메일 또는 비밀번호가 일치하지 않습니다."));
		}
		return ResponseEntity.ok(Map.of(
				"tokenType", "Bearer",
				"accessToken", token,
				"expiresIn", jwtProvider.getExpirationMs() / 1000));
	}

	@GetMapping("/api/me")
	public LoginMember me(@AuthenticationPrincipal LoginMember loginMember) {
		return loginMember;
	}
}
