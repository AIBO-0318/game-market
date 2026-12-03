package kr.ac.kopo.gamemarket.member;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kr.ac.kopo.gamemarket.auth.JwtProvider;
import kr.ac.kopo.gamemarket.auth.LoginMember;
import kr.ac.kopo.gamemarket.interest.InterestForm;
import kr.ac.kopo.gamemarket.interest.InterestService;

/**
 * 마이 페이지 (/my) - 로그인 필요 (SecurityConfig 의 anyRequest().authenticated())
 *
 * 처리 후에는 항상 /my 로 돌아가고(redirect), 결과 메시지는 flash 로 한 번만 표시
 *  - section: 메시지를 보여줄 영역 (nickname, password, interests)
 *  - message: 성공 메시지 / error: 실패 메시지
 */
@Controller
@RequestMapping("/my")
public class MyPageController {

	@Autowired
	private MemberService memberService;

	@Autowired
	private InterestService interestService;

	@Autowired
	private JwtProvider jwtProvider;

	@GetMapping
	public String myPage(@AuthenticationPrincipal LoginMember loginMember, Model model, HttpServletResponse response) {
		Member member = memberService.findByEmail(loginMember.email());
		if (member == null) {
			// 토큰은 유효한데 회원이 삭제된 경우 → 토큰 삭제 후 로그인 화면으로
			response.addHeader(HttpHeaders.SET_COOKIE, jwtProvider.clearCookie());
			return "redirect:/login";
		}

		NicknameForm nicknameForm = new NicknameForm();
		nicknameForm.setNickname(member.getNickname());

		model.addAttribute("member", member);
		model.addAttribute("interests", interestService.getInterests(member.getEmail()));
		model.addAttribute("histories", interestService.getRecentHistories(member.getEmail()));
		model.addAttribute("maxInterests", InterestService.MAX_INTERESTS);
		model.addAttribute("nicknameForm", nicknameForm);
		model.addAttribute("passwordForm", new PasswordChangeForm());
		model.addAttribute("interestForm", new InterestForm());
		return "member/mypage";
	}

	@PostMapping("/nickname")
	public String changeNickname(@AuthenticationPrincipal LoginMember loginMember,
			@Valid @ModelAttribute NicknameForm form, BindingResult result,
			HttpServletResponse response, RedirectAttributes ra) {

		if (result.hasErrors()) {
			return fail(ra, "nickname", firstError(result));
		}

		// 닉네임이 토큰에 들어 있으므로 새 토큰으로 교체해야 상단 메뉴에 바로 반영됨
		String token = memberService.changeNickname(loginMember.email(), form);
		response.addHeader(HttpHeaders.SET_COOKIE, jwtProvider.createCookie(token));
		return success(ra, "nickname", "닉네임이 변경되었습니다.");
	}

	@PostMapping("/password")
	public String changePassword(@AuthenticationPrincipal LoginMember loginMember,
			@Valid @ModelAttribute PasswordChangeForm form, BindingResult result,
			HttpServletResponse response, RedirectAttributes ra) {

		if (form.getNewPassword() != null && !form.getNewPassword().equals(form.getNewPasswordConfirm())) {
			result.rejectValue("newPasswordConfirm", "mismatch", "새 비밀번호가 일치하지 않습니다.");
		}
		if (result.hasErrors()) {
			return fail(ra, "password", firstError(result));
		}

		try {
			String token = memberService.changePassword(loginMember.email(), form);
			response.addHeader(HttpHeaders.SET_COOKIE, jwtProvider.createCookie(token));
		} catch (IllegalArgumentException e) {
			return fail(ra, "password", e.getMessage());
		}
		return success(ra, "password", "비밀번호가 변경되었습니다.");
	}

	@PostMapping("/interests")
	public String addInterest(@AuthenticationPrincipal LoginMember loginMember,
			@Valid @ModelAttribute InterestForm form, BindingResult result, RedirectAttributes ra) {

		if (result.hasErrors()) {
			return fail(ra, "interests", firstError(result));
		}
		try {
			interestService.addInterest(loginMember.email(), form.getKeyword());
		} catch (IllegalArgumentException e) {
			return fail(ra, "interests", e.getMessage());
		}
		return success(ra, "interests", "관심 소재를 저장했습니다.");
	}

	@PostMapping("/interests/{id}/delete")
	public String deleteInterest(@AuthenticationPrincipal LoginMember loginMember,
			@PathVariable("id") Long id, RedirectAttributes ra) {
		try {
			interestService.deleteInterest(loginMember.email(), id);
		} catch (IllegalArgumentException e) {
			return fail(ra, "interests", e.getMessage());
		}
		return success(ra, "interests", "관심 소재를 삭제했습니다.");
	}

	private String success(RedirectAttributes ra, String section, String message) {
		ra.addFlashAttribute("section", section);
		ra.addFlashAttribute("message", message);
		return "redirect:/my#" + section;
	}

	private String fail(RedirectAttributes ra, String section, String error) {
		ra.addFlashAttribute("section", section);
		ra.addFlashAttribute("error", error);
		return "redirect:/my#" + section;
	}

	// 검증 오류 중 첫 번째 메시지
	private String firstError(BindingResult result) {
		return result.getAllErrors().get(0).getDefaultMessage();
	}
}
