package kr.ac.kopo.gamemarket.review;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import kr.ac.kopo.gamemarket.game.Game;

/**
 * Steam 유저 리뷰 (GM_REVIEW) - 게임 1 : N 리뷰 (REV-001)
 * 게임마다 "도움이 됨" 순으로 추천 리뷰, 비추천 리뷰를 따로 받아 저장 (영어 리뷰)
 * 작성자 정보(steamid)는 분석에 필요 없으므로 저장하지 않음
 */
@Entity
@Table(name = "GM_REVIEW", indexes = @Index(name = "IX_GM_REVIEW_APP", columnList = "app_id"))
public class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "app_id")
	private Game game;

	// Steam 리뷰 번호 (recommendationid)
	@Column(nullable = false)
	private Long recommendationId;

	// 추천(true) / 비추천(false)
	@Column(nullable = false)
	private boolean votedUp;

	// 본문 (서식 태그 제거, 4000바이트까지)
	@Column(nullable = false, length = 4000)
	private String content;

	// 리뷰 작성 시점의 플레이 시간 (분)
	private Integer playtimeMinutes;

	// "도움이 됨" 투표 수
	private Integer helpfulVotes;

	private LocalDateTime writtenAt;

	protected Review() {
	}

	public Review(Game game, Long recommendationId, boolean votedUp, String content,
			Integer playtimeMinutes, Integer helpfulVotes, LocalDateTime writtenAt) {
		this.game = game;
		this.recommendationId = recommendationId;
		this.votedUp = votedUp;
		this.content = content;
		this.playtimeMinutes = playtimeMinutes;
		this.helpfulVotes = helpfulVotes;
		this.writtenAt = writtenAt;
	}

	public Long getId() { return id; }
	public Game getGame() { return game; }
	public Long getRecommendationId() { return recommendationId; }
	public boolean isVotedUp() { return votedUp; }
	public String getContent() { return content; }
	public Integer getPlaytimeMinutes() { return playtimeMinutes; }
	public Integer getHelpfulVotes() { return helpfulVotes; }
	public LocalDateTime getWrittenAt() { return writtenAt; }
}
