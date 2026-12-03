package kr.ac.kopo.gamemarket.interest;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import kr.ac.kopo.gamemarket.member.Member;

/**
 * 조회 이력 (GM_SEARCH_HISTORY) - 회원이 분석한 키워드 기록
 */
@Entity
@Table(name = "GM_SEARCH_HISTORY")
public class SearchHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id")
	private Member member;

	@Column(nullable = false, length = 200)
	private String keyword;

	// 검색 결과로 나온 유사 게임 수
	private Integer resultCount;

	@Column(nullable = false)
	private LocalDateTime searchedAt = LocalDateTime.now();

	protected SearchHistory() {
	}

	public SearchHistory(Member member, String keyword, Integer resultCount) {
		this.member = member;
		this.keyword = keyword;
		this.resultCount = resultCount;
	}

	public Long getId() { return id; }
	public Member getMember() { return member; }
	public String getKeyword() { return keyword; }
	public Integer getResultCount() { return resultCount; }
	public LocalDateTime getSearchedAt() { return searchedAt; }
	
}
