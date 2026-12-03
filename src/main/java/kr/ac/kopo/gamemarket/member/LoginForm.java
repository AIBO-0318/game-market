package kr.ac.kopo.gamemarket.member;

import jakarta.validation.constraints.NotBlank;

/**
 * 로그인 입력값 (화면 폼, JSON API 공용)
 */
public class LoginForm {

	@NotBlank(message = "이메일을 입력하세요.")
	private String email;

	@NotBlank(message = "비밀번호를 입력하세요.")
	private String password;

	public String getEmail() { return email; }
	public void setEmail(String email) { this.email = email; }
	public String getPassword() { return password; }
	public void setPassword(String password) { this.password = password; }
	
}
