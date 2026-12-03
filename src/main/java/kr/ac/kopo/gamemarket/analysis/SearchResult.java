package kr.ac.kopo.gamemarket.analysis;

import java.util.List;

/**
 * 검색 결과 (유사 게임 목록 + 시장성 리포트)
 * 키워드 검색이면 referenceGame 이 null, 게임 이름 검색이면 기준이 된 게임
 */
public record SearchResult(
		String query,
		List<String> matchedTags,   // 키워드와 매칭된 태그 이름 (게임 이름 검색이면 기준 게임의 대표 태그)
		List<ScoredGame> games,     // 유사도 높은 순
		MarketReport report,
		List<String> suggestions,   // 결과가 없을 때 추천할 비슷한 키워드
		GameInfo referenceGame,     // 게임 이름 검색의 기준 게임
		List<GameInfo> gameCandidates) { // 이름에 검색어가 들어간 게임 ("게임 이름으로 분석하기" 후보)

	/**
	 * @param score   유사도 (키워드 검색은 소재 묶음 일치도, 게임 이름 검색은 코사인 유사도 + 이름/설명 일치 가산점)
	 * @param topTags 이 게임의 주요 태그 (가중치 높은 순)
	 */
	public record ScoredGame(GameInfo game, double score, List<String> topTags) {

		// 화면 표시용 0~100
		public int similarityPercent() {
			return (int) Math.round(Math.min(1.0, score) * 100);
		}
	}

	public int count() {
		return games.size();
	}

	public boolean byGame() {
		return referenceGame != null;
	}
}
