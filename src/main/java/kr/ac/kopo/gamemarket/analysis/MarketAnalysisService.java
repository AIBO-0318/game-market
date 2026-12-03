package kr.ac.kopo.gamemarket.analysis;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import kr.ac.kopo.gamemarket.analysis.GameDataCache.Snapshot;
import kr.ac.kopo.gamemarket.analysis.GameDataCache.TagInfo;
import kr.ac.kopo.gamemarket.analysis.MarketReport.Competition;
import kr.ac.kopo.gamemarket.analysis.SearchResult.ScoredGame;
import kr.ac.kopo.gamemarket.game.TagType;
import kr.ac.kopo.gamemarket.review.PlayerNeeds;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor;
import kr.ac.kopo.gamemarket.review.ReviewKeywordService;

/**
 * 키워드 기반 유사 게임 검색 + 시장성 리포트 + 메인 대시보드
 *
 * 키워드 검색 유사도 = 소재 묶음 일치도 + 이름/설명 일치 가산점
 *  - 소재 묶음: 키워드의 말 하나에서 나온 태그들 ("농장" → Farming Sim, Farming, Agriculture), TagMatcher.groups
 *  - 게임 벡터: 태그마다 가중치 (GameDataCache 참고)
 *  - 일치도  : 묶음마다 가장 높은 태그 가중치를 묶음 IDF로 가중 평균 (matchScore), 0.5 이상이면 유사 게임
 * 게임 이름 검색은 기준 게임의 태그 가중치 벡터와 코사인 유사도 (weightedCosine)
 */
@Service
public class MarketAnalysisService {

	// 이 점수 이상인 게임만 유사 게임으로 봄 (소재 묶음 일치도, 2026-11-18 변경)
	// 예전에는 매칭 태그를 모두 같은 무게로 본 코사인 유사도 0.1 이상이라, "농장 경영"에서 경영, 경제 태그만 맞는
	// 게임(Euro Truck Simulator 2, FIFA 등)까지 들어와 572개 중 농장 게임이 99개뿐이었음
	static final double MIN_MATCH = 0.5;
	// 매칭된 태그가 없으면 게임 이름, 설명 가산점만으로 찾음 (설명에만 있어도 포함)
	static final double TEXT_MIN_SCORE = 0.1;
	static final double NAME_BONUS = 0.5;   // 게임 이름에 키워드 포함
	static final double TEXT_BONUS = 0.15;  // 설명에 키워드 포함

	static final String[] PRICE_LABELS = { "무료", "$5 미만", "$5~10", "$10~20", "$20~40", "$40 이상" };
	static final int YEARS = 15;            // 연도별 차트에 보여줄 기간
	// 최근 2년(올해, 작년) 출시 게임은 보유자가 아직 덜 쌓여 수집 기준(보유자 5만 명 이상)에 적게 들어옴
	// (2026-11-18 확인: 2016~2024년은 해마다 650~970개인데 2025년 260개, 2026년 142개) → 차트에 "집계 중"으로 표시
	static final int INCOMPLETE_YEARS = 2;

	// 게임 이름 검색: 기준 게임의 대표 태그 몇 개로, 가장 비슷한 게임 몇 개를 분석할지
	static final int REF_TAGS = 10;
	static final int REF_LIMIT = 100;
	static final double REF_MIN_SCORE = 0.2;
	static final int CANDIDATES = 5;

	// 소재를 설명하지 않는 일반 태그 (관련 태그, 대시보드 순위에서 제외)
	static final Set<String> GENERIC_TAGS = Set.of(
			"singleplayer", "multiplayer", "great soundtrack", "atmospheric", "masterpiece", "classic",
			"beautiful", "addictive", "replay value", "difficult", "funny", "free to play", "early access",
			"indie", "family friendly", "controller", "moddable", "2d", "3d", "first-person", "third person",
			"colorful", "stylized", "realistic", "story rich", "co-op", "online co-op", "pvp", "pve",
			"character customization", "violent", "gore", "nudity", "sexual content", "mature",
			"action", "adventure", "casual");

	@Autowired
	private GameDataCache cache;

	@Autowired
	private Fmt fmt;

	@Autowired
	private ReviewKeywordService reviewKeywordService;

	@Autowired
	private GameDescriptionService gameDescriptionService;

	// 플레이어 니즈: 유사 게임 중 보유자가 많은 게임 몇 개의 리뷰를 합칠지, 리뷰가 몇 개보다 적으면 "리뷰 부족" 표시
	// (2026-11-18 변경: 예전에는 유사도 상위 20개라 '농장 경영'에서 경영 태그가 없는 Stardew Valley(51위) 같은
	//  대표 게임이 빠지고 Crypto Mining Simulator, Weed Shop 3 같은 게임이 들어갔음)
	static final int NEEDS_GAMES = 20;
	static final int NEEDS_PER_MAKER = 2;   // 같은 개발사는 2개까지 (Farming Simulator 17, 19, 22, 25가 몰리지 않게)
	static final int NEEDS_MIN_REVIEWS = 200;
	// 게임 페이지: 게임 하나는 리뷰가 최대 100개(추천 50, 비추천 50)라 기준을 낮춤
	static final int GAME_NEEDS_MIN_REVIEWS = 60;
	static final int GAME_TAGS = 10;

	// ===== 3. 키워드 기반 유사 게임 검색 =====

	public SearchResult search(String query) {
		Snapshot snap = cache.get();

		// 검색어가 게임 이름이면 그 게임 기준으로 분석
		GameInfo reference = GameMatcher.find(query, snap.games().values(), snap.tags().values());
		if (reference != null) {
			return searchByGame(query, reference, snap);
		}

		Set<Long> matched = TagMatcher.match(query, snap.tags().values());
		List<Set<Long>> groups = TagMatcher.groups(query, snap.tags().values());
		double[] idf = groupIdf(groups, snap.vectors());
		double minScore = groups.isEmpty() ? TEXT_MIN_SCORE : MIN_MATCH;
		List<String> phrases = TagMatcher.phrases(query);

		List<ScoredGame> scored = new ArrayList<>();
		for (GameInfo g : snap.games().values()) {
			Map<Long, Double> vector = snap.vectors().getOrDefault(g.appId(), Map.of());
			double score = matchScore(groups, idf, vector) + textBonus(g, phrases);
			if (score >= minScore) {
				scored.add(new ScoredGame(g, score, topTags(vector, snap, 5)));
			}
		}
		// 유사도 높은 순, 같으면 보유자 많은 순
		scored.sort(Comparator.comparingDouble(ScoredGame::score).reversed()
				.thenComparing(s -> -s.game().ownersMid()));

		List<String> matchedNames = matched.stream().map(id -> snap.tags().get(id).name()).toList();
		List<GameInfo> games = scored.stream().map(ScoredGame::game).toList();
		List<String> suggestions = scored.isEmpty() ? TagMatcher.suggest(query, snap.tags().values()) : List.of();
		List<GameInfo> candidates = GameMatcher.candidates(query, snap.games().values(), CANDIDATES);
		return new SearchResult(query, matchedNames, scored, buildReport(query, matchedNames, games, matched, snap, null),
				suggestions, null, candidates);
	}

	/**
	 * 게임 이름 검색: 기준 게임의 대표 태그(가중치 그대로)를 검색 벡터로 써서 가장 비슷한 게임 100개를 분석
	 * 게임마다 유사도 점수 크기가 달라서 고정 기준 대신 상위 100개 (0.2 미만은 제외)
	 */
	private SearchResult searchByGame(String query, GameInfo reference, Snapshot snap) {
		Map<Long, Double> queryVector = new LinkedHashMap<>();
		snap.vectors().getOrDefault(reference.appId(), Map.of()).entrySet().stream()
				.filter(e -> isTopicTag(snap.tags().get(e.getKey())))
				.sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
				.limit(REF_TAGS)
				.forEach(e -> queryVector.put(e.getKey(), e.getValue()));

		List<ScoredGame> scored = new ArrayList<>();
		for (GameInfo g : snap.games().values()) {
			if (g.appId() == reference.appId()) {
				continue;
			}
			Map<Long, Double> vector = snap.vectors().getOrDefault(g.appId(), Map.of());
			double score = weightedCosine(queryVector, vector, snap.norms().getOrDefault(g.appId(), 0.0));
			if (score >= REF_MIN_SCORE) {
				scored.add(new ScoredGame(g, score, topTags(vector, snap, 5)));
			}
		}
		scored.sort(Comparator.comparingDouble(ScoredGame::score).reversed()
				.thenComparing(s -> -s.game().ownersMid()));
		if (scored.size() > REF_LIMIT) {
			scored = new ArrayList<>(scored.subList(0, REF_LIMIT));
		}

		List<String> tagNames = queryVector.keySet().stream().map(id -> snap.tags().get(id).name()).toList();
		List<GameInfo> games = scored.stream().map(ScoredGame::game).toList();
		MarketReport report = buildReport(reference.name(), tagNames, games, queryVector.keySet(), snap, reference);
		return new SearchResult(query, tagNames, scored, report, List.of(), reference, List.of());
	}

	/**
	 * 가중치가 있는 검색 벡터와 게임 벡터의 코사인 유사도
	 */
	static double weightedCosine(Map<Long, Double> queryVector, Map<Long, Double> vector, double norm) {
		double queryNorm = Math.sqrt(queryVector.values().stream().mapToDouble(w -> w * w).sum());
		if (queryNorm == 0 || norm == 0) {
			return 0;
		}
		double dot = 0;
		for (var e : queryVector.entrySet()) {
			dot += e.getValue() * vector.getOrDefault(e.getKey(), 0.0);
		}
		return dot / (queryNorm * norm);
	}

	/**
	 * 소재 묶음 일치도 (0~1, SCH-002)
	 * 묶음마다 그 묶음 태그 중 가장 높은 가중치(같은 뜻 태그는 하나만 맞아도 됨)를 구하고,
	 * 묶음의 IDF(드문 소재일수록 큼)로 가중 평균함. 흔한 소재(경영, 생존)만 맞는 게임은 기준(0.5)을 넘지 못함
	 * 예) "농장 경영": 농장 묶음 IDF 약 4.3, 경영 묶음 약 2.4
	 *     → 경영 태그만 대표 태그인 게임 2.4 / 6.7 = 0.36 (제외), 농장 태그만 대표 태그인 게임 0.64 (포함)
	 * 묶음이 하나면 그 소재 태그의 가중치 그대로 (0.5 이상 = 주요 태그)
	 */
	static double matchScore(List<Set<Long>> groups, double[] idf, Map<Long, Double> vector) {
		double sum = 0;
		double total = 0;
		for (int i = 0; i < groups.size(); i++) {
			double best = 0;
			for (Long tagId : groups.get(i)) {
				best = Math.max(best, vector.getOrDefault(tagId, 0.0));
			}
			sum += idf[i] * best;
			total += idf[i];
		}
		return total == 0 ? 0 : sum / total;
	}

	/**
	 * 묶음의 IDF = ln(분석 대상 게임 수 / 묶음 태그가 하나라도 붙은 게임 수), 리뷰 키워드(TF-IDF)와 같은 생각
	 */
	static double[] groupIdf(List<Set<Long>> groups, Map<Long, Map<Long, Double>> vectors) {
		double[] idf = new double[groups.size()];
		for (int i = 0; i < groups.size(); i++) {
			Set<Long> group = groups.get(i);
			long df = vectors.values().stream().filter(v -> group.stream().anyMatch(v::containsKey)).count();
			idf[i] = df == 0 ? 0 : Math.log((double) vectors.size() / df);
		}
		return idf;
	}

	// 이름에 키워드가 있으면 크게, 설명에만 있으면 조금 가산
	static double textBonus(GameInfo g, List<String> phrases) {
		double bonus = 0;
		String name = g.name().toLowerCase();
		for (String p : phrases) {
			if (p.length() >= 3 && name.contains(p)) {
				bonus = Math.max(bonus, NAME_BONUS);
			} else if (p.length() >= 4 && g.searchText().contains(p)) {
				bonus = Math.max(bonus, TEXT_BONUS);
			}
		}
		return bonus;
	}

	// 게임의 주요 유저 태그 (가중치 높은 순, 일반 태그 제외)
	private List<String> topTags(Map<Long, Double> vector, Snapshot snap, int limit) {
		return vector.entrySet().stream()
				.filter(e -> isTopicTag(snap.tags().get(e.getKey())))
				.sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
				.limit(limit)
				.map(e -> snap.tags().get(e.getKey()).name())
				.toList();
	}

	// 소재를 나타내는 유저 태그인지 (장르, 일반 태그 제외) - 태그 조합 통계(OPP-001)에서도 사용
	public static boolean isTopicTag(TagInfo t) {
		return t != null && t.type() == TagType.TAG && !GENERIC_TAGS.contains(t.name().toLowerCase());
	}

	// ===== 플레이어 니즈 (REV-003) =====

	/**
	 * 검색 결과 유사 게임 상위 20개의 리뷰를 합쳐 좋아하는 점, 불만인 점 키워드 계산
	 */
	public PlayerNeeds playerNeeds(SearchResult result) {
		Snapshot snap = cache.get();
		List<GameInfo> games = needsGames(result.games());

		// 게임 이름과 개발사 이름 (리뷰에서 ConcernedApe처럼 개발사를 부르는 말이 키워드로 나오지 않게)
		List<String> names = new ArrayList<>();
		games.forEach(g -> {
			names.add(g.name());
			if (g.developer() != null) {
				names.add(g.developer());
			}
		});
		if (result.referenceGame() != null) {
			names.add(result.referenceGame().name());
		}
		// 게임 이름 검색이면 matchedTags가 기준 게임의 대표 태그(relaxing, cute 등)라 빼지 않음
		List<String> topicTags = result.byGame() ? List.of() : result.matchedTags();
		Set<String> exclude = needsExcludeWords(names, snap.tags().values().stream().map(TagInfo::name).toList(),
				topicTags, result.query());

		Map<Long, String> gameNames = new LinkedHashMap<>();
		games.forEach(g -> gameNames.put(g.appId(), g.name()));
		return reviewKeywordService.playerNeeds(gameNames, exclude, NEEDS_MIN_REVIEWS);
	}

	/**
	 * 니즈 분석에 쓸 게임: 유사 게임 중 보유자 많은 순(같으면 유사도 높은 순)으로 20개, 같은 개발사는 2개까지
	 * 많이 플레이된 게임일수록 그 소재 플레이어의 의견을 대표하고 리뷰도 충분함
	 */
	static List<GameInfo> needsGames(List<ScoredGame> scored) {
		List<ScoredGame> sorted = scored.stream()
				.sorted(Comparator.comparingLong((ScoredGame s) -> s.game().ownersMid()).reversed()
						.thenComparing(Comparator.comparingDouble(ScoredGame::score).reversed()))
				.toList();
		Map<String, Integer> perMaker = new HashMap<>();
		List<GameInfo> result = new ArrayList<>();
		for (ScoredGame s : sorted) {
			String maker = makerKey(s.game().developer());
			if (maker != null && perMaker.merge(maker, 1, Integer::sum) > NEEDS_PER_MAKER) {
				continue;
			}
			result.add(s.game());
			if (result.size() >= NEEDS_GAMES) {
				break;
			}
		}
		return result;
	}

	// 개발사 비교용 이름: 첫 번째 이름만 소문자로 ("GIANTS Software, Focus" → "giants software"), 없으면 null
	static String makerKey(String developer) {
		if (developer == null) {
			return null;
		}
		String first = developer.split(",")[0].trim().toLowerCase();
		return first.isEmpty() ? null : first;
	}

	// ===== 게임 페이지 (/games/{appId}): 게임 하나의 정보 + 그 게임 리뷰 분석 =====

	/**
	 * 게임 페이지 데이터 (분석 대상이 아닌 게임이면 null)
	 */
	public GameDetail gameDetail(long appId) {
		Snapshot snap = cache.get();
		GameInfo game = snap.games().get(appId);
		if (game == null) {
			return null;
		}
		List<String> tags = topTags(snap.vectors().getOrDefault(appId, Map.of()), snap, GAME_TAGS);
		// 스토어 짧은 설명: Steam에 한국어 설명이 있으면 한국어 (처음 열 때 받아 저장), 없으면 영어
		GameDescriptionService.Description description = gameDescriptionService.describe(appId);

		// 그 게임 이름, 개발사 이름 단어만 빼고(태그에도 쓰이는 일반 단어는 남김) 리뷰 분석
		List<String> names = new ArrayList<>(List.of(game.name()));
		if (game.developer() != null) {
			names.add(game.developer());
		}
		Set<String> exclude = needsExcludeWords(names,
				snap.tags().values().stream().map(TagInfo::name).toList(), List.of(), "");
		PlayerNeeds needs = reviewKeywordService.playerNeeds(Map.of(appId, game.name()), exclude,
				GAME_NEEDS_MIN_REVIEWS);
		return new GameDetail(game, tags, description.text(), description.korean(), needs);
	}

	/**
	 * 니즈 키워드에서 뺄 단어
	 *  - 게임 이름에 들어간 단어(stardew, terraria). 단, farming, cozy처럼 Steam 태그에도 쓰이는 일반 단어는 남김
	 *  - 검색한 소재 자체(검색어, 매칭된 태그의 단어): 좀비 게임 리뷰에 zombies가 많이 나오는 건 당연하므로
	 */
	static Set<String> needsExcludeWords(Collection<String> gameNames, Collection<String> tagNames,
			Collection<String> topicTags, String query) {
		Set<String> tagWords = new HashSet<>();
		tagNames.forEach(t -> tagWords.addAll(ReviewKeywordExtractor.words(t)));

		Set<String> exclude = new HashSet<>();
		for (String name : gameNames) {
			for (String w : ReviewKeywordExtractor.words(name)) {
				if (!tagWords.contains(w)) {
					exclude.add(w);
				}
			}
		}
		topicTags.forEach(t -> exclude.addAll(ReviewKeywordExtractor.words(t)));
		exclude.addAll(ReviewKeywordExtractor.words(query));
		return exclude;
	}

	// ===== 4. 시장성 분석 리포트 =====

	private MarketReport buildReport(String query, List<String> matchedNames, List<GameInfo> games,
			Set<Long> matched, Snapshot snap, GameInfo reference) {
		int thisYear = LocalDate.now().getYear();
		List<GameInfo> paid = games.stream().filter(g -> !g.free()).toList();

		long medianPrice = medianLong(paid.stream().map(g -> (long) g.priceCents()).toList());
		long medianOwners = medianLong(games.stream().map(GameInfo::ownersMid).toList());
		long totalOwners = games.stream().mapToLong(GameInfo::ownersMid).sum();
		double revenueMin = paid.stream().mapToDouble(GameInfo::revenueMin).sum();
		double revenueMax = paid.stream().mapToDouble(GameInfo::revenueMax).sum();
		double medianRevenue = medianDouble(paid.stream().map(GameInfo::revenueMid).toList());
		double avgPositive = games.stream().filter(g -> g.positive() + g.negative() >= 10)
				.mapToDouble(GameInfo::positiveRate).average().orElse(-1);

		// 현재 동시접속자: 지금도 플레이되는 시장인지 (데이터가 있는 게임만)
		List<Long> players = games.stream().filter(g -> g.currentPlayers() != null)
				.map(g -> (long) g.currentPlayers()).toList();
		long totalPlayers = players.stream().mapToLong(Long::longValue).sum();
		long medianPlayers = medianLong(players);

		Map<String, Object> charts = new LinkedHashMap<>();

		// 연도별 출시 추이: 출시 수 + 추정 보유자 중앙값
		Map<Integer, List<GameInfo>> byYear = games.stream()
				.filter(g -> g.releaseYear() != null && g.releaseYear() <= thisYear)
				.collect(Collectors.groupingBy(GameInfo::releaseYear));
		int fromYear = Math.max(byYear.keySet().stream().min(Integer::compare).orElse(thisYear), thisYear - YEARS + 1);
		List<Integer> years = new ArrayList<>();
		List<Integer> yearCounts = new ArrayList<>();
		List<Long> yearOwners = new ArrayList<>();
		for (int y = fromYear; y <= thisYear; y++) {
			List<GameInfo> list = byYear.getOrDefault(y, List.of());
			years.add(y);
			yearCounts.add(list.size());
			yearOwners.add(medianLong(list.stream().map(GameInfo::ownersMid).toList()));
		}
		charts.put("years", years);
		charts.put("yearCounts", yearCounts);
		charts.put("yearMedianOwners", yearOwners);
		charts.put("incompleteFrom", thisYear - INCOMPLETE_YEARS + 1);

		// 가격대별 게임 수와 보유자: 게임 수 + 추정 보유자 중앙값 + 평균 긍정률
		List<List<GameInfo>> bands = priceBands(games);
		charts.put("priceLabels", List.of(PRICE_LABELS));
		charts.put("priceCounts", bands.stream().map(List::size).toList());
		charts.put("priceMedianOwners", bands.stream()
				.map(b -> medianLong(b.stream().map(GameInfo::ownersMid).toList())).toList());

		// 관련 태그: 결과 게임들에 자주 붙은 다른 태그 (기획 참고용)
		Map<String, Integer> related = countTags(games, snap, matched, 0.0);
		List<Map.Entry<String, Integer>> topRelated = related.entrySet().stream()
				.sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(10).toList();
		charts.put("relatedTags", topRelated.stream().map(e -> TagKorean.label(e.getKey())).toList());
		charts.put("relatedCounts", topRelated.stream().map(Map.Entry::getValue).toList());

		Competition competition = competition(games, thisYear);

		// 요약 문장
		List<String> summary = new ArrayList<>();
		if (reference != null) {
			summary.add("'" + reference.name() + "'와 태그 구성이 가장 비슷한 게임 " + games.size() + "개를 기준으로 분석했습니다.");
		} else {
			summary.add("'" + query + "' 관련 게임 " + games.size() + "개를 찾았습니다"
					+ (matchedNames.isEmpty() ? " (매칭된 태그가 없어 게임 이름과 설명에서 찾음)." : "."));
		}
		if (!paid.isEmpty()) {
			summary.add("유료 게임 " + paid.size() + "개의 중앙 가격은 " + fmt.price(medianPrice)
					+ ", 게임 1개당 추정 매출 중앙값은 약 " + fmt.dollars(medianRevenue) + "입니다.");
		}
		if (!games.isEmpty()) {
			summary.add("추정 보유자 중앙값은 " + fmt.korean(medianOwners) + "명"
					+ (games.size() - paid.size() > 0 ? ", 무료 게임은 " + (games.size() - paid.size()) + "개" : "")
					+ (avgPositive >= 0 ? ", 평균 긍정 평가율은 " + fmt.percent(avgPositive) : "") + "입니다.");
			if (!players.isEmpty()) {
				summary.add("지금 이 게임들을 " + fmt.korean(totalPlayers) + "명이 플레이 중이며, 게임 1개당 동시접속자 중앙값은 "
						+ fmt.korean(medianPlayers) + "명입니다.");
			}
			summary.add("경쟁 강도는 '" + competition.grade() + "'입니다.");
		}

		return new MarketReport(games.size(), games.size() - paid.size(), paid.size(), medianPrice, medianOwners,
				totalOwners, revenueMin, revenueMax, medianRevenue, avgPositive, players.size(), totalPlayers,
				medianPlayers, competition, summary, charts);
	}

	/**
	 * 경쟁 강도 = 신작 유입(최근 3년 출시 비중) + 쏠림(상위 10% 게임의 보유자 비중) + 게임 수
	 */
	private Competition competition(List<GameInfo> games, int thisYear) {
		List<GameInfo> withYear = games.stream().filter(g -> g.releaseYear() != null).toList();
		double recentShare = withYear.isEmpty() ? 0
				: (double) withYear.stream().filter(g -> g.releaseYear() >= thisYear - 2).count() / withYear.size();

		List<Long> owners = games.stream().map(GameInfo::ownersMid).sorted(Comparator.reverseOrder()).toList();
		long total = owners.stream().mapToLong(Long::longValue).sum();
		int topK = Math.max(1, (int) Math.round(games.size() * 0.1));
		long top = owners.stream().limit(topK).mapToLong(Long::longValue).sum();
		double topShare = total == 0 ? 0 : (double) top / total;

		List<String> reasons = new ArrayList<>();
		if (games.size() < 10) {
			reasons.add("유사 게임이 10개 미만이라 판단하기 어렵습니다. 다른 키워드도 함께 확인해 보세요.");
			return new Competition("판단 어려움", recentShare, topShare, reasons);
		}

		// 최근 2년 게임은 아직 적게 잡히므로(INCOMPLETE_YEARS) 실제 신작 비중은 이보다 높을 수 있음을 함께 알림
		int points = 0;
		if (recentShare >= 0.35) {
			points++;
			reasons.add("최근 3년 출시 비중이 " + fmt.percent(recentShare) + "로 신작 유입이 많습니다.");
		} else {
			reasons.add("최근 3년 출시 비중이 " + fmt.percent(recentShare)
					+ "입니다. 최근 게임은 보유자가 아직 덜 쌓여 적게 잡히므로 실제 신작 유입은 더 많을 수 있습니다.");
		}
		if (topShare >= 0.6) {
			points++;
			reasons.add("상위 10% 게임(" + topK + "개)이 추정 보유자의 " + fmt.percent(topShare) + "를 차지해 인기작 쏠림이 큽니다.");
		} else {
			reasons.add("상위 10% 게임(" + topK + "개)의 보유자 비중이 " + fmt.percent(topShare) + "로 쏠림은 크지 않습니다.");
		}
		if (games.size() >= 150) {
			points++;
			reasons.add("유사 게임이 " + games.size() + "개로 많아 차별화가 필요합니다.");
		}

		String grade = points == 0 ? "낮음" : points == 1 ? "보통" : "높음";
		return new Competition(grade, recentShare, topShare, reasons);
	}

	// ===== 5. 대시보드 =====

	public Dashboard dashboard() {
		Snapshot snap = cache.get();
		Collection<GameInfo> games = snap.games().values();
		int thisYear = LocalDate.now().getYear();
		Map<String, Object> charts = new LinkedHashMap<>();

		// 태그별 시장 규모: 그 태그가 주요 태그(가중치 0.5 이상)인 게임들의 추정 보유자 합계
		Map<String, Long> tagOwners = new HashMap<>();
		for (GameInfo g : games) {
			snap.vectors().getOrDefault(g.appId(), Map.of()).forEach((tagId, w) -> {
				TagInfo t = snap.tags().get(tagId);
				if (w >= 0.5 && isTopicTag(t)) {
					tagOwners.merge(t.name(), g.ownersMid(), Long::sum);
				}
			});
		}
		List<Map.Entry<String, Long>> topTags = tagOwners.entrySet().stream()
				.sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(15).toList();
		charts.put("tagNames", topTags.stream().map(e -> TagKorean.label(e.getKey())).toList());
		charts.put("tagOwners", topTags.stream().map(Map.Entry::getValue).toList());

		// 연도별 출시 수 + 판매 추이 (출시 연도별 추정 보유자 합계, 판매량 대신 사용)
		Map<Integer, List<GameInfo>> byYear = games.stream()
				.filter(g -> g.releaseYear() != null && g.releaseYear() <= thisYear)
				.collect(Collectors.groupingBy(GameInfo::releaseYear));
		List<Integer> years = new ArrayList<>();
		List<Integer> yearCounts = new ArrayList<>();
		List<Long> yearOwners = new ArrayList<>();
		for (int y = thisYear - YEARS + 1; y <= thisYear; y++) {
			List<GameInfo> list = byYear.getOrDefault(y, List.of());
			years.add(y);
			yearCounts.add(list.size());
			yearOwners.add(list.stream().mapToLong(GameInfo::ownersMid).sum());
		}
		charts.put("years", years);
		charts.put("yearCounts", yearCounts);
		charts.put("yearTotalOwners", yearOwners);
		charts.put("incompleteFrom", thisYear - INCOMPLETE_YEARS + 1);

		// 가격대 분포
		charts.put("priceLabels", List.of(PRICE_LABELS));
		charts.put("priceCounts", priceBands(games).stream().map(List::size).toList());

		List<GameInfo> topGames = games.stream()
				.sorted(Comparator.comparingLong(GameInfo::ownersMid).reversed()
						.thenComparing(Comparator.comparingInt(GameInfo::positive).reversed()))
				.limit(10).toList();

		int tagCount = (int) snap.vectors().values().stream().flatMap(v -> v.keySet().stream()).distinct()
				.filter(id -> {
					TagInfo t = snap.tags().get(id);
					return t != null && t.type() == TagType.TAG;
				}).count();

		return new Dashboard(games.size(), tagCount, topGames, charts);
	}

	// ===== 공통 계산 =====

	private static List<List<GameInfo>> priceBands(Collection<GameInfo> games) {
		List<List<GameInfo>> bands = new ArrayList<>();
		for (int i = 0; i < PRICE_LABELS.length; i++) {
			bands.add(new ArrayList<>());
		}
		for (GameInfo g : games) {
			bands.get(priceBand(g.priceCents())).add(g);
		}
		return bands;
	}

	static int priceBand(int cents) {
		if (cents == 0) return 0;
		if (cents < 500) return 1;
		if (cents < 1000) return 2;
		if (cents < 2000) return 3;
		if (cents < 4000) return 4;
		return 5;
	}

	// 게임들에 붙은 소재 태그 개수 (매칭된 태그, 일반 태그 제외)
	private static Map<String, Integer> countTags(List<GameInfo> games, Snapshot snap, Set<Long> exclude, double minWeight) {
		Map<String, Integer> counts = new HashMap<>();
		for (GameInfo g : games) {
			snap.vectors().getOrDefault(g.appId(), Map.of()).forEach((tagId, w) -> {
				TagInfo t = snap.tags().get(tagId);
				if (w >= minWeight && !exclude.contains(tagId) && isTopicTag(t)) {
					counts.merge(t.name(), 1, Integer::sum);
				}
			});
		}
		return counts;
	}

	public static long medianLong(List<Long> values) {
		if (values.isEmpty()) {
			return 0;
		}
		List<Long> sorted = values.stream().sorted().toList();
		int n = sorted.size();
		return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
	}

	static double medianDouble(List<Double> values) {
		if (values.isEmpty()) {
			return 0;
		}
		List<Double> sorted = values.stream().sorted().toList();
		int n = sorted.size();
		return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
	}
}
