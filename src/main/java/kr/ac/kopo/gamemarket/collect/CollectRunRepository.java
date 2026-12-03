package kr.ac.kopo.gamemarket.collect;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CollectRunRepository extends JpaRepository<CollectRun, Long> {

	// 마지막 자동 수집 결과
	Optional<CollectRun> findTopByOrderByStartedAtDesc();

	// 관리자 화면의 최근 기록
	List<CollectRun> findTop7ByOrderByStartedAtDesc();
}
