package kr.ac.kopo.gamemarket.member;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 마이 페이지 - 비밀번호 변경 입력값
 */
public class PasswordChangeForm {

	@NotBlank(message = "현재 비밀번호를 입력하세요.")
	private String currentPassword;

	@NotBlank(message = "새 비밀번호를 입력하세요.")
	@Size(min = 8, max = 20, message = "새 비밀번호는 8~20자로 입력하세요.")
	private String newPassword;

	@NotBlank(message = "새 비밀번호 확인을 입력하세요.")
	private String newPasswordConfirm;

	public String getCurrentPassword() { return currentPassword; }
	public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
	public String getNewPassword() { return newPassword; }
	public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
	public String getNewPasswordConfirm() { return newPasswordConfirm; }
	public void setNewPasswordConfirm(String newPasswordConfirm) { this.newPasswordConfirm = newPasswordConfirm; }
}
