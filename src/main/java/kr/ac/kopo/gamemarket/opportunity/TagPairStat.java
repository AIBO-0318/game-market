package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import kr.ac.kopo.gamemarket.game.Tag;

/**
 * 태그 조합 통계 (GM_TAG_PAIR_STAT) - 태그 두 개 조합마다 1행 (OPP-001 통계, OPP-002 기회 점수)
 * 새벽 자동 수집이 끝난 뒤 전부 지우고 다시 계산해 저장, 화면은 저장된 값만 읽음
 *
 * 1만 개가 넘는 행을 한 번에 저장하므로 IDENTITY 대신 시퀀스로 번호를 미리 받아
 * 여러 행을 한 번에 INSERT (application.yml hibernate.jdbc.batch_size)
 */
@Entity
@Table(name = "GM_TAG_PAIR_STAT", uniqueConstraints = @UniqueConstraint(columnNames = { "tag1_id", "tag2_id" }))
public class TagPairStat {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "tag_pair_stat_seq")
	@SequenceGenerator(name = "tag_pair_stat_seq", sequenceName = "GM_TAG_PAIR_STAT_SEQ", allocationSize = 100)
	private Long id;

	// 두 태그 (tag1 id < tag2 id)
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tag1_id")
	private Tag tag1;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tag2_id")
	private Tag tag2;

	// 두 태그가 함께 주요 태그로 붙은 게임 수 (공급)
	@Column(nullable = false)
	private int gameCount;

	// 추정 보유자 중앙값 (수요)
	@Column(nullable = false)
	private long medianOwners;

	// 리뷰 수(긍정 + 부정) 중앙값 (수요)
	@Column(nullable = false)
	private long medianReviews;

	// 최근 3년 출시 비중 (0~1, 높으면 경쟁이 늘고 있음)
	@Column(nullable = false)
	private double recentShare;

	// 기회 점수 (OPP-002) = 수요 백분위 - 공급 백분위 (-100 ~ 100)
	// (OPP-002 전에 만든 테이블에 컬럼을 추가하므로 NULL 허용, 계산 후에는 항상 값이 있음)
	private Double opportunityScore;

	// 가장 많은 게임을 낸 개발사 또는 퍼블리셔의 비중 (0~1) - 0.4 이상이면 시리즈 쏠림 (추천, 순위에서 제외)
	private Double makerShare;

	// 수요 백분위 (보유자 중앙값, 리뷰 수 중앙값 백분위의 평균, 0~100) - 점수 설명용
	private Double demandPercentile;

	// 공급 백분위 (게임 수 백분위, 0~100) - 점수 설명용
	private Double supplyPercentile;

	@Column(nullable = false)
	private LocalDateTime calculatedAt;

	protected TagPairStat() {
	}

	public TagPairStat(Tag tag1, Tag tag2, int gameCount, long medianOwners, long medianReviews, double recentShare,
			double makerShare, double demandPercentile, double supplyPercentile, double opportunityScore, LocalDateTime calculatedAt) {
		this.tag1 = tag1;
		this.tag2 = tag2;
		this.gameCount = gameCount;
		this.medianOwners = medianOwners;
		this.medianReviews = medianReviews;
		this.recentShare = recentShare;
		this.makerShare = makerShare;
		this.demandPercentile = demandPercentile;
		this.supplyPercentile = supplyPercentile;
		this.opportunityScore = opportunityScore;
		this.calculatedAt = calculatedAt;
	}

	// 한 회사 시리즈가 대부분이라 새 게임의 기회로 보기 어려운 조합인지 (추천, 순위에서 제외)
	public boolean isFranchise() {
		return makerShare != null && makerShare >= TagPairCalculator.FRANCHISE_SHARE;
	}

	// 최근 3년 출시 비중이 높아 경쟁이 늘고 있는 조합인지 (화면 경고)
	public boolean isCompetitionRising() {
		return recentShare >= TagPairCalculator.RECENT_WARN;
	}

	public Long getId() { return id; }
	public Tag getTag1() { return tag1; }
	public Tag getTag2() { return tag2; }
	public int getGameCount() { return gameCount; }
	public long getMedianOwners() { return medianOwners; }
	public long getMedianReviews() { return medianReviews; }
	public double getRecentShare() { return recentShare; }
	public Double getOpportunityScore() { return opportunityScore; }
	public Double getMakerShare() { return makerShare; }
	public Double getDemandPercentile() { return demandPercentile; }
	public Double getSupplyPercentile() { return supplyPercentile; }
	public LocalDateTime getCalculatedAt() { return calculatedAt; }
}
