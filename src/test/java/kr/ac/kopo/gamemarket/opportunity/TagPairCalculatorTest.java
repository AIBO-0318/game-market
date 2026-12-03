package kr.ac.kopo.gamemarket.opportunity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import kr.ac.kopo.gamemarket.analysis.GameInfo;
import kr.ac.kopo.gamemarket.opportunity.TagPairCalculator.PairStat;

/**
 * 태그 조합 통계 계산 테스트 (DB 없이 실행)
 */
class TagPairCalculatorTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 11, 16);

	// 태그 id: 1 Farming Sim, 2 Zombies, 3 Survival, 9 일반 태그(Indie 같은 것)
	private static final long FARMING = 1, ZOMBIES = 2, SURVIVAL = 3, GENERIC = 9;

	private final List<GameInfo> games = new ArrayList<>();
	private final Map<Long, Map<Long, Double>> vectors = new HashMap<>();

	private void add(long appId, long owners, int reviews, LocalDate released, Map<Long, Double> vector) {
		add(appId, owners, reviews, released, vector, "dev" + appId, "pub" + appId);
	}

	private void add(long appId, long owners, int reviews, LocalDate released, Map<Long, Double> vector,
			String developer, String publisher) {
		games.add(new GameInfo(appId, "game" + appId, released, 999, owners, owners, reviews, 0, null, developer,
				publisher, ""));
		vectors.put(appId, vector);
	}

	private List<PairStat> calc() {
		return TagPairCalculator.calculate(games, vectors, id -> id != GENERIC, TODAY);
	}

	private static PairStat find(List<PairStat> stats, long a, long b) {
		return stats.stream().filter(s -> s.tag1Id() == a && s.tag2Id() == b).findFirst().orElse(null);
	}

	@Test
	void 조합별_게임수와_중앙값() {
		// 농장 + 좀비 게임 5개 (보유자 10만~50만, 리뷰 100~500)
		for (int i = 1; i <= 5; i++) {
			add(i, i * 100_000L, i * 100, LocalDate.of(2020, 1, 1), Map.of(FARMING, 1.0, ZOMBIES, 0.8));
		}
		PairStat s = find(calc(), FARMING, ZOMBIES);
		assertEquals(5, s.gameCount());
		assertEquals(300_000L, s.medianOwners());
		assertEquals(300L, s.medianReviews());
	}

	@Test
	void 게임_5개_미만_조합은_제외() {
		for (int i = 1; i <= 4; i++) {
			add(i, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0));
		}
		assertTrue(calc().isEmpty());
	}

	@Test
	void 가중치_낮은_태그와_일반_태그는_조합에서_뺌() {
		for (int i = 1; i <= 5; i++) {
			// 생존은 가중치 0.3이라 주요 태그가 아님, 일반 태그는 소재가 아님
			add(i, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 0.5, SURVIVAL, 0.3, GENERIC, 1.0));
		}
		List<PairStat> stats = calc();
		assertEquals(1, stats.size());
		assertEquals(FARMING, stats.get(0).tag1Id());
		assertEquals(ZOMBIES, stats.get(0).tag2Id());
	}

	@Test
	void 최근_3년_출시_비중은_출시일을_아는_게임만으로() {
		add(1, 100_000L, 100, LocalDate.of(2025, 5, 1), Map.of(FARMING, 1.0, ZOMBIES, 1.0)); // 최근
		add(2, 100_000L, 100, LocalDate.of(2024, 1, 1), Map.of(FARMING, 1.0, ZOMBIES, 1.0)); // 최근 (3년 안)
		add(3, 100_000L, 100, LocalDate.of(2018, 1, 1), Map.of(FARMING, 1.0, ZOMBIES, 1.0));
		add(4, 100_000L, 100, LocalDate.of(2015, 1, 1), Map.of(FARMING, 1.0, ZOMBIES, 1.0));
		add(5, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0)); // 출시일 모름
		assertEquals(0.5, find(calc(), FARMING, ZOMBIES).recentShare(), 1e-9);
	}

	@Test
	void 백분위는_0부터_100까지_동점은_같은_값() {
		double[] p = TagPairCalculator.percentiles(new long[] { 30, 10, 20, 20, 40 });
		assertEquals(75.0, p[0], 1e-9);
		assertEquals(0.0, p[1], 1e-9);
		assertEquals(37.5, p[2], 1e-9); // 20 두 개는 2번째, 3번째 순위의 평균
		assertEquals(37.5, p[3], 1e-9);
		assertEquals(100.0, p[4], 1e-9);
		assertEquals(50.0, TagPairCalculator.percentiles(new long[] { 7 })[0], 1e-9);
	}

	@Test
	void 수요_높고_공급_적은_조합이_기회_점수_1위() {
		List<PairStat> pairs = List.of(
				new PairStat(1, 2, 500, 100_000, 500, 0.1, 0.1),   // 레드오션: 게임 많고 수요 낮음
				new PairStat(1, 3, 6, 2_000_000, 20_000, 0.1, 0.2), // 블루오션: 게임 적고 수요 높음
				new PairStat(2, 3, 50, 350_000, 2_000, 0.1, 0.1));
		List<TagPairCalculator.Score> s = TagPairCalculator.scores(pairs);
		assertEquals(-100.0, s.get(0).opportunityScore(), 1e-9);
		assertEquals(100.0, s.get(1).opportunityScore(), 1e-9);
		assertEquals(0.0, s.get(2).opportunityScore(), 1e-9);
		// 점수 = 수요 백분위 - 공급 백분위
		assertEquals(100.0, s.get(1).demandPercentile(), 1e-9);
		assertEquals(0.0, s.get(1).supplyPercentile(), 1e-9);
	}

	@Test
	void 한_회사_게임이_많으면_시리즈_쏠림() {
		// 5개 중 3개가 같은 회사 (이름 뒤 법인 표기는 무시하고 첫 이름만 비교)
		add(1, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0), "Capcom", "Capcom");
		add(2, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0), "CAPCOM Co., Ltd.", "Capcom");
		add(3, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0), "Capcom", "Capcom");
		add(4, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0), "Valve", "Valve");
		add(5, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0), null, null);
		PairStat s = find(calc(), FARMING, ZOMBIES);
		assertEquals(0.6, s.makerShare(), 1e-9);
		assertTrue(s.makerShare() >= TagPairCalculator.FRANCHISE_SHARE);
	}

	@Test
	void 회사가_다_다르면_쏠림_낮음() {
		for (int i = 1; i <= 5; i++) {
			add(i, 100_000L, 100, null, Map.of(FARMING, 1.0, ZOMBIES, 1.0));
		}
		assertEquals(0.2, find(calc(), FARMING, ZOMBIES).makerShare(), 1e-9);
	}

	@Test
	void 태그_순서와_관계없이_같은_조합() {
		assertEquals(TagPairCalculator.pairKey(3, 7), TagPairCalculator.pairKey(7, 3));
		long key = TagPairCalculator.pairKey(7, 3);
		assertEquals(3, key >>> 32);
		assertEquals(7, key & 0xFFFFFFFFL);
	}
}
