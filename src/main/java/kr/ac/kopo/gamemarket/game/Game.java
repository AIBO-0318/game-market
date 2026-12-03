package kr.ac.kopo.gamemarket.game;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * 게임 (GM_GAME) - Steam 수집 데이터
 * PK는 Steam appid를 그대로 사용
 */
@Entity
@Table(name = "GM_GAME")
public class Game {

	@Id
	private Long appId;

	@Column(nullable = false, length = 500)
	private String name;

	// Steam 스토어 앱 종류 (game, dlc, demo ...) - 분석은 game만 대상, 상세 수집 전이면 null
	@Column(length = 20)
	private String appType;

	private LocalDate releaseDate;

	// 정가 (USD 센트 단위, 무료면 0)
	private Integer priceCents;

	@Column(length = 2000)
	private String shortDescription;

	// 스토어 짧은 설명 한국어판 (REV-006, 게임 페이지를 처음 열 때 받음) - Steam에 공식 한국어 설명이 없으면 null
	// 한글은 글자당 3바이트라 Oracle VARCHAR2 4,000바이트 안에 들도록 1,000자까지
	@Column(length = 1000)
	private String shortDescriptionKo;

	// 한국어 설명 확인 시각 - null이면 아직 안 받음 (한국어 설명이 없는 게임도 시각을 남겨 다시 부르지 않음)
	private LocalDateTime descriptionKoCheckedAt;

	@Column(length = 500)
	private String developer;

	@Column(length = 500)
	private String publisher;

	// 리뷰 수 (SteamSpy positive, negative)
	private Integer positiveReviews;
	private Integer negativeReviews;

	// 추정 보유자 수 범위 (SteamSpy owners 값 "1,000,000 .. 2,000,000" 을 나눠 저장)
	private Long ownersMin;
	private Long ownersMax;

	// 현재 동시접속자 수 (Steam Web API GetNumberOfCurrentPlayers) - 데이터가 없는 게임은 null
	private Integer currentPlayers;

	// 동시접속자 수 확인 시각
	private LocalDateTime playersCheckedAt;

	// 상세 수집(태그, 출시일, 설명) 완료 시각 - null이면 목록만 수집된 상태
	private LocalDateTime collectedAt;

	// 리뷰 본문 수집 시각 (GM_REVIEW, REV-001) - null이면 아직 안 받음
	private LocalDateTime reviewsCollectedAt;

	// 게임 1 : N 게임-태그 (태그 투표수 포함)
	@OneToMany(mappedBy = "game", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<GameTag> gameTags = new ArrayList<>();

	protected Game() {
	}

	public Game(Long appId, String name) {
		this.appId = appId;
		this.name = name;
	}

	// 연관관계 편의 메서드
	public void addTag(Tag tag, Integer votes) {
		gameTags.add(new GameTag(this, tag, votes));
	}

	public Long getAppId() { return appId; }
	public String getName() { return name; }
	public String getAppType() { return appType; }
	public LocalDate getReleaseDate() { return releaseDate; }
	public Integer getPriceCents() { return priceCents; }
	public String getShortDescription() { return shortDescription; }
	public String getShortDescriptionKo() { return shortDescriptionKo; }
	public LocalDateTime getDescriptionKoCheckedAt() { return descriptionKoCheckedAt; }
	public String getDeveloper() { return developer; }
	public String getPublisher() { return publisher; }
	public Integer getPositiveReviews() { return positiveReviews; }
	public Integer getNegativeReviews() { return negativeReviews; }
	public Long getOwnersMin() { return ownersMin; }
	public Long getOwnersMax() { return ownersMax; }
	public Integer getCurrentPlayers() { return currentPlayers; }
	public LocalDateTime getPlayersCheckedAt() { return playersCheckedAt; }
	public LocalDateTime getCollectedAt() { return collectedAt; }
	public LocalDateTime getReviewsCollectedAt() { return reviewsCollectedAt; }
	public List<GameTag> getGameTags() { return gameTags; }

	public void setName(String name) { this.name = name; }
	public void setAppType(String appType) { this.appType = appType; }
	public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }
	public void setPriceCents(Integer priceCents) { this.priceCents = priceCents; }
	public void setShortDescription(String shortDescription) { this.shortDescription = shortDescription; }
	public void setDeveloper(String developer) { this.developer = developer; }
	public void setPublisher(String publisher) { this.publisher = publisher; }
	public void setPositiveReviews(Integer positiveReviews) { this.positiveReviews = positiveReviews; }
	public void setNegativeReviews(Integer negativeReviews) { this.negativeReviews = negativeReviews; }
	public void setOwnersMin(Long ownersMin) { this.ownersMin = ownersMin; }
	public void setOwnersMax(Long ownersMax) { this.ownersMax = ownersMax; }
	public void setCurrentPlayers(Integer currentPlayers) { this.currentPlayers = currentPlayers; }
	public void setPlayersCheckedAt(LocalDateTime playersCheckedAt) { this.playersCheckedAt = playersCheckedAt; }
	public void setCollectedAt(LocalDateTime collectedAt) { this.collectedAt = collectedAt; }
	public void setReviewsCollectedAt(LocalDateTime reviewsCollectedAt) { this.reviewsCollectedAt = reviewsCollectedAt; }
}
