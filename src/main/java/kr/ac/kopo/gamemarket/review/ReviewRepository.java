package kr.ac.kopo.gamemarket.review;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.QueryHint;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	// 다시 수집할 때 그 게임의 기존 리뷰를 한 번에 삭제
	@Modifying
	@Query("delete from Review r where r.game.appId = :appId")
	int deleteByAppId(@Param("appId") long appId);

	// 키워드 추출용: 여러 게임의 리뷰 본문 (엔티티 대신 필요한 값만, 예시 문장을 도움 많은 리뷰에서 고르도록 도움 수 많은 순)
	@Query("select new kr.ac.kopo.gamemarket.review.ReviewText(r.game.appId, r.votedUp, r.content, r.writtenAt) from Review r "
			+ "where r.game.appId in :appIds order by r.helpfulVotes desc nulls last, r.id")
	List<ReviewText> findTexts(@Param("appIds") Collection<Long> appIds);

	// IDF 기준 통계용 표본: 번호를 sample로 나눈 나머지가 0인 리뷰 본문 (한꺼번에 메모리에 올리지 않게 Stream으로)
	@Query("select r.content from Review r where mod(r.id, :sample) = 0")
	@QueryHints(@QueryHint(name = "org.hibernate.fetchSize", value = "1000"))
	Stream<String> streamSampleContents(@Param("sample") int sample);
}
