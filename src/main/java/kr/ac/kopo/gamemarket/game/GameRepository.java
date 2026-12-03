package kr.ac.kopo.gamemarket.game;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface GameRepository extends JpaRepository<Game, Long> {

	// 상세 수집 완료 / 대기 개수
	long countByCollectedAtIsNotNull();

	long countByCollectedAtIsNull();

	// 상세 수집 대기 중인 appid (보유자 많은 게임부터)
	@Query("select g.appId from Game g where g.collectedAt is null order by g.ownersMax desc nulls last, g.appId")
	List<Long> findPendingAppIds(Pageable pageable);

	// 상세 정보가 오래된 appid (자동 수집 때 다시 받음, 오래된 것부터)
	@Query("select g.appId from Game g where g.collectedAt < :before order by g.collectedAt, g.appId")
	List<Long> findStaleAppIds(@Param("before") LocalDateTime before);

	// 분석 대상: 상세 수집이 끝난 "game" (DLC, 데모 등 제외)
	@Query("select g from Game g where g.collectedAt is not null and g.appType = 'game'")
	List<Game> findAnalyzableGames();

	long countByCollectedAtIsNotNullAndAppType(String appType);

	// 동시접속자 갱신 대상: 분석 대상 게임 appid (보유자 많은 게임부터)
	@Query("select g.appId from Game g where g.collectedAt is not null and g.appType = 'game' order by g.ownersMax desc nulls last, g.appId")
	List<Long> findAnalyzableAppIds();

	// 동시접속자 수를 확인한 게임 수
	long countByPlayersCheckedAtIsNotNull();

	// 리뷰 수집 대상: 분석 대상 게임 중 리뷰를 아직 안 받은 appid (보유자 많은 게임부터)
	@Query("select g.appId from Game g where g.collectedAt is not null and g.appType = 'game' and g.reviewsCollectedAt is null order by g.ownersMax desc nulls last, g.appId")
	List<Long> findReviewPendingAppIds(Pageable pageable);

	// 리뷰가 오래된 appid (자동 수집 때 다시 받음, 오래된 것부터)
	@Query("select g.appId from Game g where g.appType = 'game' and g.reviewsCollectedAt < :before order by g.reviewsCollectedAt, g.appId")
	List<Long> findReviewStaleAppIds(@Param("before") LocalDateTime before);

	// 리뷰를 받은 게임 수
	long countByReviewsCollectedAtIsNotNull();

	// 한국어 설명 저장 (게임 페이지에서 받은 값, 게임-태그는 건드리지 않게 이 두 칸만 바꿈)
	@Transactional
	@Modifying
	@Query("update Game g set g.shortDescriptionKo = :ko, g.descriptionKoCheckedAt = :checkedAt where g.appId = :appId")
	int updateDescriptionKo(@Param("appId") long appId, @Param("ko") String ko, @Param("checkedAt") LocalDateTime checkedAt);
}
