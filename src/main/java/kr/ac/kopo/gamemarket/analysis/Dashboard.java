package kr.ac.kopo.gamemarket.analysis;

import java.util.List;
import java.util.Map;

/**
 * 메인 대시보드 (수집된 전체 게임 기준)
 */
public record Dashboard(
		int gameCount,             // 분석 대상 게임 수
		int tagCount,              // 사용된 유저 태그 종류
		List<GameInfo> topGames,   // 추정 보유자 상위 게임
		Map<String, Object> charts) {
}
