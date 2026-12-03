package kr.ac.kopo.gamemarket.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.kopo.gamemarket.analysis.GameDataCache.TagInfo;
import kr.ac.kopo.gamemarket.analysis.SearchResult.ScoredGame;
import kr.ac.kopo.gamemarket.game.TagType;

/**
 * 키워드 매칭, 유사도 계산 테스트 (DB 없이 실행)
 */
class AnalysisLogicTest {

	private static final List<TagInfo> TAGS = List.of(
			new TagInfo(1, "Farming Sim", TagType.TAG),
			new TagInfo(2, "Farming", TagType.TAG),
			new TagInfo(3, "Zombies", TagType.TAG),
			new TagInfo(4, "Survival", TagType.TAG),
			new TagInfo(5, "Rogue-like", TagType.TAG),   // SteamSpy 실제 표기 (하이픈)
			new TagInfo(6, "Rogue-lite", TagType.TAG),
			new TagInfo(7, "Simulation", TagType.TAG),
			new TagInfo(8, "Platformer", TagType.TAG),
			new TagInfo(9, "RPG", TagType.GENRE),
			new TagInfo(10, "Open World", TagType.TAG),
			new TagInfo(11, "World War II", TagType.TAG),
			new TagInfo(12, "Mechs", TagType.TAG),
			new TagInfo(13, "Robots", TagType.TAG),
			new TagInfo(14, "Open World Survival Craft", TagType.TAG),
			new TagInfo(15, "Crafting", TagType.TAG));

	@Test
	void 영어_키워드_매칭() {
		assertEquals(Set.of(1L, 2L), TagMatcher.match("farming sim", TAGS));
		assertEquals(Set.of(3L), TagMatcher.match("zombie", TAGS));            // 복수형
		assertEquals(Set.of(5L, 6L), TagMatcher.match("rogue", TAGS));         // 앞부분
		assertEquals(Set.of(5L), TagMatcher.match("roguelike", TAGS));         // 하이픈 무시 (Rogue-like)
		assertEquals(Set.of(5L), TagMatcher.match("rogue-like", TAGS));
		assertEquals(Set.of(8L), TagMatcher.match("platform", TAGS));
		assertEquals(Set.of(9L), TagMatcher.match("RPG", TAGS));               // 대소문자 무시
		assertEquals(Set.of(10L, 14L), TagMatcher.match("open world", TAGS));  // Open World Survival Craft 포함, World War II는 제외
	}

	@Test
	void 따옴표는_태그_이름과_정확히_같을_때만() {
		// 따옴표 없으면 부분 일치까지, 있으면 그 태그만 (블루오션 조합 링크)
		assertEquals(Set.of(10L, 14L), TagMatcher.match("open world", TAGS));
		assertEquals(Set.of(10L), TagMatcher.match("\"Open World\"", TAGS));
		assertEquals(Set.of(1L), TagMatcher.match("\"Farming Sim\"", TAGS));
		assertEquals(Set.of(5L), TagMatcher.match("\"Rogue-like\"", TAGS));
		assertEquals(Set.of(), TagMatcher.match("\"farm\"", TAGS));             // 정확히 같은 태그가 없으면 매칭 없음
		// 따옴표 구절과 일반 구절을 쉼표로 함께
		assertEquals(Set.of(3L, 1L), TagMatcher.match("zombie, \"Farming Sim\"", TAGS));
		assertEquals("\"Co-op Campaign\"", TagMatcher.quote("Co-op Campaign"));
	}

	@Test
	void 한글_키워드_매칭() {
		assertEquals(Set.of(3L, 4L), TagMatcher.match("좀비 생존", TAGS));
		assertEquals(Set.of(1L, 2L), TagMatcher.match("농장", TAGS));
		assertEquals(Set.of(5L, 6L, 3L), TagMatcher.match("로그라이크, 좀비", TAGS)); // 쉼표로 여러 개
	}

	@Test
	void 한글_띄어쓰기_무시와_동의어() {
		assertEquals(Set.of(10L), TagMatcher.match("오픈 월드", TAGS));
		assertEquals(Set.of(10L), TagMatcher.match("오픈월드", TAGS));
		assertEquals(Set.of(10L), TagMatcher.match("오픈필드", TAGS));
		assertEquals(Set.of(12L, 13L), TagMatcher.match("메카", TAGS));
		assertEquals(Set.of(4L, 14L, 15L), TagMatcher.match("생존 크래프트", TAGS));
		assertEquals(Set.of(4L, 14L, 15L), TagMatcher.match("생존크래프트", TAGS));
	}

	@Test
	void 비슷한_키워드_추천() {
		assertTrue(TagMatcher.suggest("오픈윌드", TAGS).contains("오픈월드"));    // 한 글자 오타
		assertTrue(TagMatcher.suggest("rogeulike", TAGS).contains("Rogue-like"));
		assertTrue(TagMatcher.suggest("asdfqwer", TAGS).isEmpty());
		assertEquals(1, TagMatcher.editDistance("오픈필드", "오픈월드"));
	}

	@Test
	void 매칭_없음() {
		assertTrue(TagMatcher.match("asdfgh", TAGS).isEmpty());
		assertTrue(TagMatcher.match("sim", TAGS).isEmpty());                    // 너무 짧은 부분 일치는 무시
	}

	@Test
	void 소재_묶음() {
		// 한글 사전 항목 하나가 한 묶음 (같은 뜻 태그)
		assertEquals(List.of(Set.of(3L), Set.of(4L)), TagMatcher.groups("좀비 생존", TAGS));
		assertEquals(List.of(Set.of(1L, 2L)), TagMatcher.groups("농장", TAGS));
		// 구절 전체가 태그 이름이면 한 소재, 아니면 단어마다 다른 소재
		assertEquals(List.of(Set.of(1L, 2L)), TagMatcher.groups("farming sim", TAGS));
		assertEquals(List.of(Set.of(10L, 14L)), TagMatcher.groups("open world", TAGS));
		assertEquals(List.of(Set.of(3L), Set.of(4L)), TagMatcher.groups("zombie survival", TAGS));
		// 더 긴 태그 이름의 일부일 뿐이면 한 소재로 묶지 않음 (Open World만, Survival만 있는 게임이 다 들어오지 않게)
		assertEquals(List.of(Set.of(4L), Set.of(10L), Set.of(14L)), TagMatcher.groups("open world survival", TAGS));
		// 큰따옴표, 쉼표
		assertEquals(List.of(Set.of(3L), Set.of(1L)), TagMatcher.groups("zombie, \"Farming Sim\"", TAGS));
		assertTrue(TagMatcher.groups("asdfgh", TAGS).isEmpty());
	}

	@Test
	void 소재_묶음_일치도() {
		// 농장 묶음(1, 2)은 드물고(IDF 4), 생존 묶음(4)은 흔함(IDF 2)
		List<Set<Long>> groups = List.of(Set.of(1L, 2L), Set.of(4L));
		double[] idf = { 4.0, 2.0 };
		Map<Long, Double> farmOnly = Map.of(2L, 1.0, 7L, 0.5);      // 같은 뜻 태그(Farming) 하나만 맞아도 됨
		Map<Long, Double> survivalOnly = Map.of(4L, 1.0, 7L, 0.8);   // 흔한 소재만 맞음
		Map<Long, Double> both = Map.of(1L, 1.0, 4L, 0.5);

		assertEquals(4.0 / 6, MarketAnalysisService.matchScore(groups, idf, farmOnly), 1e-9);
		assertEquals(2.0 / 6, MarketAnalysisService.matchScore(groups, idf, survivalOnly), 1e-9);
		assertEquals(5.0 / 6, MarketAnalysisService.matchScore(groups, idf, both), 1e-9);
		assertTrue(MarketAnalysisService.matchScore(groups, idf, farmOnly) >= MarketAnalysisService.MIN_MATCH);
		assertTrue(MarketAnalysisService.matchScore(groups, idf, survivalOnly) < MarketAnalysisService.MIN_MATCH);
		// 묶음이 하나면 그 태그 가중치 그대로 (0.5 이상 = 주요 태그)
		assertEquals(0.4, MarketAnalysisService.matchScore(List.of(Set.of(4L)), new double[] { 3.0 }, Map.of(4L, 0.4)), 1e-9);
		assertEquals(0, MarketAnalysisService.matchScore(List.of(), new double[0], farmOnly));
	}

	@Test
	void 소재_묶음_IDF() {
		Map<Long, Map<Long, Double>> vectors = Map.of(
				1L, Map.of(1L, 1.0), 2L, Map.of(4L, 1.0), 3L, Map.of(4L, 1.0), 4L, Map.of(2L, 0.3, 4L, 1.0));
		double[] idf = MarketAnalysisService.groupIdf(List.of(Set.of(1L, 2L), Set.of(4L), Set.of(99L)), vectors);
		assertEquals(Math.log(4.0 / 2), idf[0], 1e-9);  // 농장 묶음: 게임 2개 (1, 4)
		assertEquals(Math.log(4.0 / 3), idf[1], 1e-9);  // 생존: 게임 3개
		assertEquals(0, idf[2]);                        // 붙은 게임 없음
	}

	@Test
	void 중앙값과_가격대() {
		assertEquals(3, MarketAnalysisService.medianLong(List.of(5L, 1L, 3L)));
		assertEquals(2, MarketAnalysisService.medianLong(List.of(1L, 3L)));
		assertEquals(0, MarketAnalysisService.medianLong(List.of()));
		assertEquals(0, MarketAnalysisService.priceBand(0));
		assertEquals(1, MarketAnalysisService.priceBand(499));
		assertEquals(3, MarketAnalysisService.priceBand(1499));
		assertEquals(5, MarketAnalysisService.priceBand(5999));
	}

	@Test
	void 숫자_표시() {
		Fmt fmt = new Fmt();
		assertEquals("1,234", fmt.korean(1234));
		assertEquals("3.5만", fmt.korean(35_000));
		assertEquals("1.2억", fmt.korean(120_000_000));
		assertEquals("무료", fmt.price(0));
		assertEquals("$14.99", fmt.price(1499));
		assertEquals("42%", fmt.percent(0.42));
		assertEquals("-", fmt.percent(-1));
	}

	@Test
	void 게임_이름_매칭() {
		GameInfo maple = game(216150, "MapleStory", 1_500_000);
		GameInfo pubg = game(578080, "PUBG: BATTLEGROUNDS", 150_000_000);
		GameInfo stardew = game(413150, "Stardew Valley", 35_000_000);
		GameInfo zombies = game(1, "Zombies", 10_000);
		List<GameInfo> games = List.of(maple, pubg, stardew, zombies);

		assertEquals("pubgbattlegrounds", GameMatcher.key("PUBG: BATTLEGROUNDS™"));
		// 영어 이름 (띄어쓰기, 대소문자 무시)
		assertEquals(stardew, GameMatcher.find("stardew valley", games, TAGS));
		assertEquals(stardew, GameMatcher.find("StardewValley", games, TAGS));
		// 한글 이름, 줄임말 사전
		assertEquals(maple, GameMatcher.find("메이플스토리", games, TAGS));
		assertEquals(pubg, GameMatcher.find("배그", games, TAGS));
		// 태그 이름과 같으면 키워드 검색 우선, 쉼표면 키워드 검색
		assertEquals(null, GameMatcher.find("zombies", games, TAGS));
		assertEquals(null, GameMatcher.find("stardew valley, 좀비", games, TAGS));
		// 이름 일부는 바로 분석하지 않고 후보로만
		assertEquals(null, GameMatcher.find("stardew", games, TAGS));
		assertEquals(List.of(stardew), GameMatcher.candidates("stardew", games, 5));
		assertTrue(GameMatcher.candidates("메이플", games, 5).contains(maple));
	}

	@Test
	void 니즈_분석_게임은_보유자_많은_순_같은_개발사는_2개까지() {
		List<ScoredGame> scored = new ArrayList<>();
		// 유사도는 높지만 보유자가 적은 게임
		scored.add(new ScoredGame(dev(1, "Niche Farm", 100_000, "Small Studio"), 0.99, List.of()));
		// 같은 개발사 시리즈 4편 (보유자 많음)
		for (int i = 0; i < 4; i++) {
			scored.add(new ScoredGame(dev(10 + i, "Farming Simulator " + i, 3_000_000 - i, "GIANTS Software, Focus"), 0.8, List.of()));
		}
		scored.add(new ScoredGame(dev(20, "Stardew Valley", 30_000_000, "ConcernedApe"), 0.64, List.of()));
		scored.add(new ScoredGame(dev(21, "No Developer", 3_000_000, null), 0.7, List.of()));

		List<Long> ids = MarketAnalysisService.needsGames(scored).stream().map(GameInfo::appId).toList();
		// 보유자 많은 순(같으면 유사도 높은 순: 10이 21보다 먼저), GIANTS는 2편만, 개발사 정보가 없는 게임은 제한 없음
		assertEquals(List.of(20L, 10L, 21L, 11L, 1L), ids);
		assertEquals("giants software", MarketAnalysisService.makerKey("GIANTS Software, Focus"));
		assertEquals(null, MarketAnalysisService.makerKey(" "));
	}

	private static GameInfo dev(long appId, String name, long owners, String developer) {
		return new GameInfo(appId, name, null, 999, owners, owners, 0, 0, null, developer, developer, "");
	}

	@Test
	void 가중치_코사인_유사도() {
		Map<Long, Double> query = Map.of(1L, 1.0, 2L, 0.5);
		// 같은 방향이면 1
		assertEquals(1.0, MarketAnalysisService.weightedCosine(query, query, norm(query)), 1e-9);
		// 겹치는 태그가 없으면 0
		Map<Long, Double> other = Map.of(3L, 1.0);
		assertEquals(0, MarketAnalysisService.weightedCosine(query, other, norm(other)));
		// 기준 게임의 대표 태그가 주요 태그일수록 높음
		Map<Long, Double> close = Map.of(1L, 1.0, 2L, 0.4, 3L, 0.2);
		Map<Long, Double> far = Map.of(1L, 0.2, 3L, 1.0);
		assertTrue(MarketAnalysisService.weightedCosine(query, close, norm(close))
				> MarketAnalysisService.weightedCosine(query, far, norm(far)));
	}

	private static GameInfo game(long appId, String name, long owners) {
		return new GameInfo(appId, name, null, 0, owners, owners, 0, 0, null, null, null, name.toLowerCase());
	}

	private static double norm(Map<Long, Double> v) {
		return Math.sqrt(v.values().stream().mapToDouble(w -> w * w).sum());
	}

	@Test
	void 니즈_제외_단어() {
		Set<String> exclude = MarketAnalysisService.needsExcludeWords(
				List.of("Stardew Valley", "Cozy Farming Story"),
				List.of("Farming Sim", "Cozy", "Zombies", "Story Rich"),
				List.of("Zombies"), "zombie survival");
		// 게임 이름 단어는 제외
		assertTrue(exclude.contains("stardew"));
		assertTrue(exclude.contains("valley"));
		// 태그에도 쓰이는 일반 단어는 남김
		assertFalse(exclude.contains("cozy"));
		assertFalse(exclude.contains("farming"));
		assertFalse(exclude.contains("story"));
		// 검색한 소재 자체(매칭된 태그, 검색어)는 제외 (복수형은 단수 키로)
		assertTrue(exclude.contains("zomby"));
		assertTrue(exclude.contains("zombie"));
		assertTrue(exclude.contains("survival"));
	}
}
