package kr.ac.kopo.gamemarket.interest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 마이 페이지 - 관심 소재 추가 입력값
 */
public class InterestForm {

	@NotBlank(message = "관심 소재 키워드를 입력하세요.")
	@Size(max = 50, message = "키워드는 50자 이하로 입력하세요.")
	private String keyword;

	public String getKeyword() { return keyword; }
	public void setKeyword(String keyword) { this.keyword = keyword; }
}
