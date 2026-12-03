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
import jakarta.persistence.UniqueConstraint;
import kr.ac.kopo.gamemarket.member.Member;

/**
 * 관심 소재 (GM_INTEREST_KEYWORD) - 회원이 저장한 소재 키워드
 */

@Entity
@Table(name = "GM_INTEREST_KEYWORD", uniqueConstraints = @UniqueConstraint(columnNames = { "member_id", "keyword" }))
public class InterestKeyword {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id")
	private Member member;

	@Column(nullable = false, length = 100)
	private String keyword;

	@Column(nullable = false)
	private LocalDateTime createdAt = LocalDateTime.now();

	protected InterestKeyword() {
	}

	public InterestKeyword(Member member, String keyword) {
		this.member = member;
		this.keyword = keyword;
	}

	public Long getId() { return id; }
	public Member getMember() { return member; }
	public String getKeyword() { return keyword; }
	public LocalDateTime getCreatedAt() { return createdAt; }
	
}
