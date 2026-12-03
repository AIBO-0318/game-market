package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongPredicate;

import kr.ac.kopo.gamemarket.analysis.GameInfo;
import kr.ac.kopo.gamemarket.analysis.MarketAnalysisService;

/**
 * 태그 조합 통계 계산 (OPP-001) - DB 없이 계산만 (테스트하기 쉽게 static)
 *
 * 게임마다 주요 소재 태그(가중치 0.5 이상, 장르와 일반 태그 제외)를 골라 두 개씩 짝지은 뒤,
 * 조합마다 그 두 태그가 함께 붙은 게임들로
 *  - 게임 수 (공급)
 *  - 추정 보유자 중앙값, 리뷰 수 중앙값 (수요)
 *  - 최근 3년 안에 출시된 게임 비중 (경쟁이 늘고 있는지)
 *  - 한 회사(개발사 또는 퍼블리셔) 게임의 비중 (시리즈 쏠림, OPP-002)
 * 를 계산함. 게임이 5개 미만인 조합은 수치를 믿기 어려워 뺌
 */
public final class TagPairCalculator {

	public static final double MIN_WEIGHT = 0.5; // 주요 태그 기준 (가장 많이 투표된 태그의 절반 이상)
	public static final int MIN_GAMES = 5;
	public static final int RECENT_YEARS = 3;

	// 최근 3년 출시 비중이 이 값 이상이면 "경쟁 증가" 경고 (OPP-002)
	// 2026-11-16 기준 조합 1만 2천여 개의 중앙값 20%, 상위 10%가 40%
	public static final double RECENT_WARN = 0.4;

	// 한 회사 게임이 이 비중 이상이면 "시리즈 쏠림"으로 보고 추천, 순위에서 뺌 (OPP-002)
	// 게임 수가 적은 조합은 대형 시리즈 몇 편만으로 수요가 높게 나옴
	// (2026-11-16 확인: 기회 점수 상위 100개 중 40개가 이 경우. 예: Zombies + Remake는 5개 중 3개가 바이오하자드)
	public static final double FRANCHISE_SHARE = 0.4;

	/**
	 * 기회 점수 (OPP-002)
	 * @param demandPercentile 수요 백분위 (보유자 중앙값 백분위와 리뷰 수 중앙값 백분위의 평균, 0~100)
	 * @param supplyPercentile 공급 백분위 (게임 수 백분위, 0~100)
	 * @param opportunityScore 수요 백분위 - 공급 백분위 (-100 ~ 100, 소수 첫째 자리)
	 */
	public record Score(double demandPercentile, double supplyPercentile, double opportunityScore) {
	}

	/**
	 * 조합 하나의 통계 (tag1Id < tag2Id)
	 * @param recentShare 출시일을 아는 게임 중 최근 3년 출시 비중 (0~1), 출시일을 아는 게임이 없으면 0
	 * @param makerShare 가장 많은 게임을 낸 개발사 또는 퍼블리셔의 비중 (0~1, 둘 중 큰 값)
	 */
	public record PairStat(long tag1Id, long tag2Id, int gameCount, long medianOwners, long medianReviews,
			double recentShare, double makerShare) {
	}

	private TagPairCalculator() {
	}

	/**
	 * @param games 분석 대상 게임
	 * @param vectors 게임별 {태그 id: 가중치} (GameDataCache)
	 * @param topicTag 소재 태그인지 (태그 id로 판단)
	 * @param today 최근 3년 기준일
	 * @return 게임 수 많은 순 조합 통계
	 */
	public static List<PairStat> calculate(Collection<GameInfo> games, Map<Long, Map<Long, Double>> vectors,
			LongPredicate topicTag, LocalDate today) {
		// 조합 → 그 조합이 붙은 게임들
		Map<Long, List<GameInfo>> byPair = new HashMap<>();
		for (GameInfo game : games) {
			List<Long> tags = primaryTags(vectors.get(game.appId()), topicTag);
			for (int i = 0; i < tags.size(); i++) {
				for (int j = i + 1; j < tags.size(); j++) {
					byPair.computeIfAbsent(pairKey(tags.get(i), tags.get(j)), k -> new ArrayList<>()).add(game);
				}
			}
		}

		LocalDate recentFrom = today.minusYears(RECENT_YEARS);
		List<PairStat> result = new ArrayList<>();
		byPair.forEach((key, list) -> {
			if (list.size() < MIN_GAMES) {
				return;
			}
			long medianOwners = MarketAnalysisService.medianLong(list.stream().map(GameInfo::ownersMid).toList());
			long medianReviews = MarketAnalysisService.medianLong(
					list.stream().map(g -> (long) g.positive() + g.negative()).toList());
			long dated = list.stream().filter(g -> g.releaseDate() != null).count();
			long recent = list.stream().filter(g -> g.releaseDate() != null && !g.releaseDate().isBefore(recentFrom))
					.count();
			double makerShare = Math.max(topShare(list, GameInfo::developer), topShare(list, GameInfo::publisher));
			result.add(new PairStat(key >>> 32, key & 0xFFFFFFFFL, list.size(), medianOwners, medianReviews,
					dated == 0 ? 0 : (double) recent / dated, makerShare));
		});
		result.sort(Comparator.comparingInt(PairStat::gameCount).reversed()
				.thenComparingLong(PairStat::tag1Id).thenComparingLong(PairStat::tag2Id));
		return result;
	}

	/**
	 * 조합마다 기회 점수 계산 (OPP-002) - 결과는 pairs와 같은 순서
	 * 수요가 다른 조합보다 높을수록, 공급(게임 수)이 다른 조합보다 적을수록 점수가 높음
	 */
	public static List<Score> scores(List<PairStat> pairs) {
		int n = pairs.size();
		double[] owners = percentiles(pairs.stream().mapToLong(PairStat::medianOwners).toArray());
		double[] reviews = percentiles(pairs.stream().mapToLong(PairStat::medianReviews).toArray());
		double[] supply = percentiles(pairs.stream().mapToLong(PairStat::gameCount).toArray());

		List<Score> result = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			double demand = (owners[i] + reviews[i]) / 2;
			result.add(new Score(round1(demand), round1(supply[i]), round1(demand - supply[i])));
		}
		return result;
	}

	/**
	 * 백분위 (0~100) - 가장 작은 값 0, 가장 큰 값 100
	 * 같은 값끼리는 같은 백분위(동점 순위의 평균)를 줌
	 * (보유자는 SteamSpy 범위의 가운데 값이라 같은 값이 많아서, 순서대로 매기면 같은 값인데 점수가 달라짐)
	 */
	static double[] percentiles(long[] values) {
		int n = values.length;
		double[] result = new double[n];
		if (n == 1) {
			result[0] = 50;
			return result;
		}
		Integer[] order = new Integer[n];
		for (int i = 0; i < n; i++) {
			order[i] = i;
		}
		Arrays.sort(order, Comparator.comparingLong(i -> values[i]));

		int start = 0;
		while (start < n) {
			int end = start;
			while (end + 1 < n && values[order[end + 1]] == values[order[start]]) {
				end++;
			}
			double avgRank = (start + end) / 2.0; // 0부터 센 순위의 평균
			for (int k = start; k <= end; k++) {
				result[order[k]] = avgRank / (n - 1) * 100;
			}
			start = end + 1;
		}
		return result;
	}

	private static double round1(double v) {
		return Math.round(v * 10) / 10.0;
	}

	/**
	 * 가장 많은 게임을 낸 회사의 비중 (0~1)
	 * 회사 이름은 첫 번째 이름만 비교 ("Capcom, Capcom Co., Ltd." → "capcom"), 이름이 없는 게임은 서로 다른 회사로 봄
	 */
	static double topShare(List<GameInfo> games, Function<GameInfo, String> maker) {
		Map<String, Integer> counts = new HashMap<>();
		int top = 0;
		for (GameInfo g : games) {
			String name = makerKey(maker.apply(g));
			if (name == null) {
				continue;
			}
			int c = counts.merge(name, 1, Integer::sum);
			top = Math.max(top, c);
		}
		return games.isEmpty() ? 0 : Math.max(top, 1) / (double) games.size();
	}

	static String makerKey(String name) {
		if (name == null) {
			return null;
		}
		String first = name.split(",")[0].trim().toLowerCase();
		return first.isEmpty() ? null : first;
	}

	/** 게임의 주요 소재 태그 id (작은 id부터) */
	static List<Long> primaryTags(Map<Long, Double> vector, LongPredicate topicTag) {
		if (vector == null) {
			return List.of();
		}
		return vector.entrySet().stream()
				.filter(e -> e.getValue() >= MIN_WEIGHT && topicTag.test(e.getKey()))
				.map(Map.Entry::getKey)
				.sorted()
				.toList();
	}

	// 두 태그 id를 long 하나로 (작은 id가 앞 32비트)
	static long pairKey(long a, long b) {
		long lo = Math.min(a, b);
		long hi = Math.max(a, b);
		return (lo << 32) | hi;
	}
}
