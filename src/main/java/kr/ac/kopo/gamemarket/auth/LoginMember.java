package kr.ac.kopo.gamemarket.auth;

/**
 * JWT에서 꺼낸 로그인 회원 정보 (SecurityContext의 principal)
 * 컨트롤러에서 @AuthenticationPrincipal LoginMember loginMember 로 받을 수 있음
 */
public record LoginMember(String email, String nickname, String role) {
}
