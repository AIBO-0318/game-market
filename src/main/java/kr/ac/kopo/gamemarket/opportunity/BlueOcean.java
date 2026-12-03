package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDateTime;
import java.util.List;

import kr.ac.kopo.gamemarket.analysis.GameInfo;

/**
 * 블루오션 조합 추천 (OPP-003) - 분석 리포트의 "내 소재에 더할 태그"
 *
 * @param baseTags 기준 태그 (검색어와 매칭된 소재 태그, 게임 이름 검색이면 기준 게임의 대표 태그)
 * @param combos 기회 점수 높은 순 추천 (더할 태그마다 1개)
 * @param totalPairs 비교 대상 전체 조합 수 (기회 점수 설명용)
 * @param calculatedAt 태그 조합 통계를 계산한 시각 (계산 전이면 null)
 * @param topGamesAll 수집한 분석 대상 게임 수 (OPP-005 평균 비율 설명용, 붙이기 전이면 0)
 * @param steamGamesAll Steam 전체 게임 수 (OPP-005, 모르면 null)
 */
public record BlueOcean(List<String> baseTags, List<Combo> combos, long totalPairs, LocalDateTime calculatedAt,
		int topGamesAll, Integer steamGamesAll) {

	// Steam 전체 게임 수를 붙이기 전 (OpportunityService)
	public BlueOcean(List<String> baseTags, List<Combo> combos, long totalPairs, LocalDateTime calculatedAt) {
		this(baseTags, combos, totalPairs, calculatedAt, 0, null);
	}

	/**
	 * @param baseTagId 기준 태그 id (GM_TAG)
	 * @param addTagId 더할 태그 id (GM_TAG)
	 * @param searchQuery 이 조합으로 다시 분석할 검색어 (쉼표 검색)
	 * @param examples 이 조합의 대표 게임 (보유자 많은 순 3개)
	 * @param topGames 두 태그가 붙어 있는 수집 게임 수 (주요 태그가 아니어도 셈, Steam 검색과 같은 기준, OPP-005)
	 * @param steamGames 두 태그가 붙어 있는 Steam 전체 게임 수 (OPP-005, 모르면 null)
	 */
	public record Combo(long baseTagId, String baseTag, long addTagId, String addTag, int gameCount, long medianOwners,
			double opportunityScore, double demandPercentile, double supplyPercentile, boolean competitionRising,
			String searchQuery, List<GameInfo> examples, int topGames, Integer steamGames) {

		public Combo withSteam(int topGames, Integer steamGames) {
			return new Combo(baseTagId, baseTag, addTagId, addTag, gameCount, medianOwners, opportunityScore,
					demandPercentile, supplyPercentile, competitionRising, searchQuery, examples, topGames, steamGames);
		}

		// Steam 전체 중 보유자 상위권(수집 대상)에 든 비율 (%), Steam 수를 모르면 null
		public Double topShare() {
			return share(topGames, steamGames);
		}
	}

	public BlueOcean withSteam(List<Combo> combos, int topGamesAll, Integer steamGamesAll) {
		return new BlueOcean(baseTags, combos, totalPairs, calculatedAt, topGamesAll, steamGamesAll);
	}

	// Steam 전체 게임 중 수집 대상 비율 (%) - 조합 비율과 비교할 평균
	public Double topShareAll() {
		return share(topGamesAll, steamGamesAll);
	}

	// 상위권 비율 (%) - Steam 검색은 지역 제한, 판매 중지 게임을 빼고 세므로 100%를 넘지 않게 자름
	static Double share(int top, Integer steam) {
		if (steam == null || steam <= 0) {
			return null;
		}
		return Math.min(100.0, 100.0 * top / steam);
	}

	public boolean calculated() {
		return calculatedAt != null;
	}

	public boolean empty() {
		return combos.isEmpty();
	}
}
