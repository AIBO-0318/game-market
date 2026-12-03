package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TagPairStatRepository extends JpaRepository<TagPairStat, Long> {

	// 기준 태그 중 하나가 들어간 조합 (시리즈 쏠림 제외), 기회 점수 높은 순 - OPP-003 추천용
	@Query("select s from TagPairStat s join fetch s.tag1 join fetch s.tag2"
			+ " where (s.tag1.id in :tagIds or s.tag2.id in :tagIds) and s.makerShare < :maxMakerShare"
			+ " order by s.opportunityScore desc, s.gameCount desc")
	List<TagPairStat> findOpportunitiesWith(@Param("tagIds") Collection<Long> tagIds,
			@Param("maxMakerShare") double maxMakerShare);

	// 전체 조합 중 기회 점수 높은 순 (시리즈 쏠림 제외) - OPP-004 대시보드 순위용
	@Query("select s from TagPairStat s join fetch s.tag1 join fetch s.tag2"
			+ " where s.makerShare < :maxMakerShare order by s.opportunityScore desc, s.gameCount desc")
	List<TagPairStat> findTopOpportunities(@Param("maxMakerShare") double maxMakerShare, Pageable pageable);

	// 마지막 계산 시각 (관리자 화면 표시, 한 번도 계산 안 했으면 null)
	@Query("select max(s.calculatedAt) from TagPairStat s")
	LocalDateTime findLastCalculatedAt();
}
