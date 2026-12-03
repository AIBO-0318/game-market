package kr.ac.kopo.gamemarket.analysis;

import java.util.List;
import java.util.Map;

/**
 * 시장성 분석 리포트 (검색 결과 게임군 기준)
 */
public record MarketReport(
		int gameCount,
		int freeCount,
		int paidCount,
		long medianPriceCents,     // 유료 게임 중앙 가격
		long medianOwners,         // 추정 보유자 중앙값
		long totalOwners,          // 추정 보유자 합계
		double revenueMin,         // 유료 게임 추정 매출 합계 (USD, 범위)
		double revenueMax,
		double medianRevenue,      // 유료 게임 1개당 추정 매출 중앙값
		double avgPositiveRate,    // 평균 긍정 평가율 (리뷰 10개 이상 게임), 없으면 -1
		int playersGameCount,      // 동시접속자 데이터가 있는 게임 수
		long totalPlayers,         // 현재 동시접속자 합계
		long medianPlayers,        // 현재 동시접속자 중앙값 (데이터가 있는 게임 기준)
		Competition competition,
		List<String> summary,      // 요약 문장
		Map<String, Object> charts // 차트 데이터 (JSON으로 화면에 전달)
) {

	/**
	 * 경쟁 강도
	 * @param grade       낮음 / 보통 / 높음 / 판단 어려움
	 * @param recentShare 최근 3년 출시 비중 (0~1)
	 * @param topShare    추정 보유자 상위 10% 게임이 차지하는 비중 (0~1, 클수록 소수 인기작 쏠림)
	 */
	public record Competition(String grade, double recentShare, double topShare, List<String> reasons) {
	}
}
