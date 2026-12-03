package kr.ac.kopo.gamemarket.auth;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * 모든 화면(Model)에 loginMember 를 넣어줌 → 상단 메뉴에서 로그인 상태 표시
 * 비로그인 시 null
 */
@ControllerAdvice(annotations = Controller.class)
public class LoginMemberAdvice {

	@ModelAttribute("loginMember")
	public LoginMember loginMember() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getPrincipal() instanceof LoginMember loginMember) {
			return loginMember;
		}
		return null;
	}
}
