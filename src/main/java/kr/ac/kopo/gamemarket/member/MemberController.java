package kr.ac.kopo.gamemarket.member;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kr.ac.kopo.gamemarket.auth.JwtProvider;
import kr.ac.kopo.gamemarket.auth.LoginMember;

/**
 * 회원가입 / 로그인 화면
 * 로그아웃은 SecurityConfig 의 logout 설정이 처리 (POST /logout)
 */

@Controller
public class MemberController {

	@Autowired
	private MemberService memberService;

	@Autowired
	private JwtProvider jwtProvider;

	@GetMapping("/signup")
	public String signupForm(@AuthenticationPrincipal LoginMember loginMember, Model model) {
		if (loginMember != null) {
			return "redirect:/";
		}
		model.addAttribute("signupForm", new SignupForm());
		return "member/signup";
	}

	@PostMapping("/signup")
	public String signup(@Valid @ModelAttribute("signupForm") SignupForm form, BindingResult result) {

		// 비밀번호 확인 일치 여부
		if (form.getPassword() != null && !form.getPassword().equals(form.getPasswordConfirm())) {
			result.rejectValue("passwordConfirm", "mismatch", "비밀번호가 일치하지 않습니다.");
		}
		if (result.hasErrors()) {
			return "member/signup";
		}

		try {
			memberService.signup(form);
		} catch (IllegalArgumentException e) {
			// 이메일 중복
			result.rejectValue("email", "duplicate", e.getMessage());
			return "member/signup";
		}

		return "redirect:/login?signup";
	}

	@GetMapping("/login")
	public String loginForm(@AuthenticationPrincipal LoginMember loginMember,
			@RequestParam(value = "redirect", required = false) String redirect, Model model) {
		if (loginMember != null) {
			return "redirect:/";
		}
		model.addAttribute("loginForm", new LoginForm());
		model.addAttribute("redirect", redirect);
		return "member/login";
	}

	@PostMapping("/login")
	public String login(@Valid @ModelAttribute("loginForm") LoginForm form, BindingResult result,
			@RequestParam(value = "redirect", required = false) String redirect,
			HttpServletResponse response, Model model) {

		model.addAttribute("redirect", redirect);
		if (result.hasErrors()) {
			return "member/login";
		}

		String token = memberService.login(form);
		if (token == null) {
			model.addAttribute("loginError", "이메일 또는 비밀번호가 일치하지 않습니다.");
			return "member/login";
		}

		// JWT를 HttpOnly 쿠키로 발급 (자바스크립트에서 읽을 수 없음)
		response.addHeader(HttpHeaders.SET_COOKIE, jwtProvider.createCookie(token));

		return "redirect:" + safeRedirect(redirect);
	}

	// 외부 사이트로 튕기지 않도록 내부 경로(/로 시작)만 허용
	private String safeRedirect(String redirect) {
		if (redirect != null && redirect.startsWith("/") && !redirect.startsWith("//") && !redirect.contains("\\")) {
			return redirect;
		}
		return "/";
	}
}
