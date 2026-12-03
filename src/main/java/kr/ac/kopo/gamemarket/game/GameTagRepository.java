package kr.ac.kopo.gamemarket.game;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GameTagRepository extends JpaRepository<GameTag, Long> {

	// 태그 벡터 계산용: [appId, tagId, votes] (분석 대상 게임만)
	@Query("select gt.game.appId, gt.tag.id, gt.votes from GameTag gt"
			+ " where gt.game.collectedAt is not null and gt.game.appType = 'game'")
	List<Object[]> findVectorRows();
}
