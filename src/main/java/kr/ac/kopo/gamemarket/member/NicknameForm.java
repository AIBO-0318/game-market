package kr.ac.kopo.gamemarket.member;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 마이 페이지 - 닉네임 변경 입력값
 */
public class NicknameForm {

	@NotBlank(message = "닉네임을 입력하세요.")
	@Size(min = 2, max = 20, message = "닉네임은 2~20자로 입력하세요.")
	private String nickname;

	public String getNickname() { return nickname; }
	public void setNickname(String nickname) { this.nickname = nickname; }
}
