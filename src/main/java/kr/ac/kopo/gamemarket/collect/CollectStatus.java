package kr.ac.kopo.gamemarket.collect;

import java.util.List;

/**
 * 수집 작업 진행 상황 (관리자 화면에서 2초마다 조회)
 */
public record CollectStatus(
		boolean running,
		String phase,          // 대기 / 목록 수집 / 상세 수집 / 리뷰 수집 / 동시접속자 갱신
		int processed,
		int total,
		int errorCount,
		String current,        // 지금 처리 중인 게임, 페이지
		String startedAt,
		String finishedAt,
		long remainingSeconds, // 예상 남은 시간
		List<String> logs      // 최근 로그 (최신이 위)
) {
}
