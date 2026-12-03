package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.ac.kopo.gamemarket.analysis.GameDataCache;
import kr.ac.kopo.gamemarket.analysis.GameDataCache.Snapshot;
import kr.ac.kopo.gamemarket.analysis.GameInfo;
import kr.ac.kopo.gamemarket.analysis.MarketAnalysisService;
import kr.ac.kopo.gamemarket.analysis.SearchResult;
import kr.ac.kopo.gamemarket.analysis.TagMatcher;
import kr.ac.kopo.gamemarket.game.TagRepository;
import kr.ac.kopo.gamemarket.opportunity.TagPairCalculator.PairStat;
import kr.ac.kopo.gamemarket.opportunity.TagPairCalculator.Score;

/**
 * 블루오션 조합 추천 (차별화 B)
 * OPP-001: 태그 조합 통계를 계산해 GM_TAG_PAIR_STAT에 저장 (새벽 자동 수집 마지막 단계, 관리자 버튼)
 * OPP-002: 같이 저장할 때 조합마다 기회 점수 (수요 백분위 - 공급 백분위)
 * OPP-003: 분석 리포트에서 내 소재에 더할 태그 추천
 * OPP-004: 메인 대시보드의 전체 기회 조합 Top 10
 */
@Service
public class OpportunityService {

	private static final Logger log = LoggerFactory.getLogger(OpportunityService.class);

	/**
	 * 계산 결과 요약 (관리자 화면 로그)
	 * @param pairCount 저장한 조합 수 (게임 5개 이상)
	 * @param gameCount 계산에 쓴 분석 대상 게임 수
	 * @param best 기회 점수 1위 조합 (시리즈 쏠림 제외, 관리자 로그 확인용)
	 * @param millis 걸린 시간
	 */
	public record RecalcResult(int pairCount, int gameCount, String best, long millis) {
	}

	@Autowired
	private GameDataCache cache;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private TagPairStatRepository tagPairStatRepository;

	/**
	 * 태그 조합 통계를 전부 지우고 최신 데이터로 다시 계산해 저장 (한 트랜잭션, 실패하면 이전 값 유지)
	 */
	@Transactional
	public RecalcResult recalculateTagPairs() {
		long start = System.currentTimeMillis();

		// 수집으로 보유자, 리뷰 수가 바뀌었을 수 있으므로 분석 데이터를 새로 읽음
		cache.invalidate();
		Snapshot snap = cache.get();

		List<PairStat> pairs = TagPairCalculator.calculate(snap.games().values(), snap.vectors(),
				tagId -> MarketAnalysisService.isTopicTag(snap.tags().get(tagId)), LocalDate.now());

		// OPP-002: 조합끼리 비교한 기회 점수
		List<Score> scores = TagPairCalculator.scores(pairs);

		LocalDateTime now = LocalDateTime.now();
		List<TagPairStat> rows = new ArrayList<>(pairs.size());
		String best = "-";
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < pairs.size(); i++) {
			PairStat p = pairs.get(i);
			Score s = scores.get(i);
			// getReferenceById: 태그를 SELECT 하지 않고 id만 연결
			rows.add(new TagPairStat(tagRepository.getReferenceById(p.tag1Id()), tagRepository.getReferenceById(p.tag2Id()),
					p.gameCount(), p.medianOwners(), p.medianReviews(), p.recentShare(), p.makerShare(),
					s.demandPercentile(), s.supplyPercentile(), s.opportunityScore(), now));
			if (p.makerShare() < TagPairCalculator.FRANCHISE_SHARE && s.opportunityScore() > bestScore) {
				bestScore = s.opportunityScore();
				best = snap.tags().get(p.tag1Id()).name() + " + " + snap.tags().get(p.tag2Id()).name()
						+ " (기회 점수 " + s.opportunityScore() + ", 게임 " + p.gameCount() + "개)";
			}
		}

		tagPairStatRepository.deleteAllInBatch();
		tagPairStatRepository.saveAll(rows);
		tagPairStatRepository.flush(); // INSERT까지 끝난 시간을 재려고 커밋 전에 DB로 보냄

		long millis = System.currentTimeMillis() - start;
		log.info("태그 조합 통계: 게임 {}개, 조합 {}개, 1위 {} ({}ms)", snap.games().size(), rows.size(), best, millis);
		return new RecalcResult(rows.size(), snap.games().size(), best, millis);
	}

	// ===== OPP-003 내 소재에 더할 태그 추천 =====

	static final int RECOMMEND = 5;           // 추천 조합 수
	static final int EXAMPLES = 3;            // 조합마다 대표 게임 수
	static final int MAX_BASE_TAGS = 5;       // 키워드 검색에서 기준으로 쓸 매칭 태그 수
	static final int GAME_SEARCH_BASE_TAGS = 3; // 게임 이름 검색이면 기준 게임의 대표 태그 3개만

	/**
	 * 분석 리포트의 블루오션 조합 추천
	 * 기준 태그(내 소재)와 짝지은 조합 중 기회 점수가 높은 순으로, 더할 태그가 겹치지 않게 5개
	 * (시리즈 쏠림 조합 제외, 기준 태그끼리의 조합은 이미 내 소재라 제외)
	 */
	@Transactional(readOnly = true)
	public BlueOcean recommend(SearchResult result) {
		Snapshot snap = cache.get();
		LocalDateTime calculatedAt = tagPairStatRepository.findLastCalculatedAt();
		long totalPairs = tagPairStatRepository.count();

		// 기준 태그 이름 → 소재 태그 id (같은 이름의 장르가 있어도 유저 태그만)
		Map<String, Long> topicIds = new HashMap<>();
		snap.tags().values().stream().filter(MarketAnalysisService::isTopicTag)
				.forEach(t -> topicIds.putIfAbsent(t.name(), t.id()));
		int limit = result.byGame() ? GAME_SEARCH_BASE_TAGS : MAX_BASE_TAGS;
		Map<Long, String> base = new LinkedHashMap<>();
		for (String name : result.matchedTags()) {
			Long id = topicIds.get(name);
			if (id != null && base.size() < limit) {
				base.put(id, name);
			}
		}
		if (base.isEmpty() || calculatedAt == null) {
			return new BlueOcean(List.copyOf(base.values()), List.of(), totalPairs, calculatedAt);
		}

		List<BlueOcean.Combo> combos = new ArrayList<>();
		Set<Long> usedAddTags = new HashSet<>();
		for (TagPairStat s : tagPairStatRepository.findOpportunitiesWith(base.keySet(), TagPairCalculator.FRANCHISE_SHARE)) {
			long id1 = s.getTag1().getId();
			long id2 = s.getTag2().getId();
			boolean has1 = base.containsKey(id1);
			boolean has2 = base.containsKey(id2);
			if (has1 && has2) {
				continue; // 기준 태그끼리 (이미 내 소재)
			}
			long baseId = has1 ? id1 : id2;
			long addId = has1 ? id2 : id1;
			if (!usedAddTags.add(addId)) {
				continue; // 같은 태그를 다른 기준 태그로 또 추천하지 않음 (점수 높은 쪽만)
			}
			String addName = snap.tags().get(addId).name();
			// 더할 태그는 따옴표로 감싸 그 태그만 정확히 찾게 함 ("Building"이 Deckbuilding에 걸리지 않게)
			String query = (result.byGame() ? TagMatcher.quote(base.get(baseId)) : result.query()) + ", "
					+ TagMatcher.quote(addName);
			combos.add(new BlueOcean.Combo(baseId, base.get(baseId), addId, addName, s.getGameCount(), s.getMedianOwners(),
					s.getOpportunityScore(), s.getDemandPercentile(), s.getSupplyPercentile(), s.isCompetitionRising(),
					query, examples(snap, baseId, addId), 0, null));
			if (combos.size() >= RECOMMEND) {
				break;
			}
		}
		return new BlueOcean(List.copyOf(base.values()), combos, totalPairs, calculatedAt);
	}

	// ===== OPP-004 전체 기회 조합 순위 (메인 대시보드) =====

	static final int TOP = 10;
	static final int TOP_CANDIDATES = 500; // 태그가 겹치는 조합을 건너뛰므로 넉넉히 읽음

	/**
	 * 메인 대시보드의 기회 조합 Top 10 (소재를 정하지 않은 사용자의 아이디어용)
	 * 시리즈 쏠림 조합은 빼고, 한 태그가 순위에 한 번만 나오게 함
	 * (상위권은 Extraction Shooter처럼 한 태그가 여러 조합으로 반복되기 쉬워 다양한 아이디어를 보여주려고)
	 */
	@Transactional(readOnly = true)
	public BlueOcean topOpportunities() {
		LocalDateTime calculatedAt = tagPairStatRepository.findLastCalculatedAt();
		long totalPairs = tagPairStatRepository.count();
		if (calculatedAt == null) {
			return new BlueOcean(List.of(), List.of(), totalPairs, null);
		}
		Snapshot snap = cache.get();

		List<BlueOcean.Combo> combos = new ArrayList<>();
		Set<Long> usedTags = new HashSet<>();
		for (TagPairStat s : tagPairStatRepository.findTopOpportunities(TagPairCalculator.FRANCHISE_SHARE,
				PageRequest.of(0, TOP_CANDIDATES))) {
			long id1 = s.getTag1().getId();
			long id2 = s.getTag2().getId();
			if (usedTags.contains(id1) || usedTags.contains(id2)) {
				continue;
			}
			usedTags.add(id1);
			usedTags.add(id2);
			String name1 = s.getTag1().getName();
			String name2 = s.getTag2().getName();
			combos.add(new BlueOcean.Combo(id1, name1, id2, name2, s.getGameCount(), s.getMedianOwners(),
					s.getOpportunityScore(), s.getDemandPercentile(), s.getSupplyPercentile(), s.isCompetitionRising(),
					TagMatcher.quote(name1) + ", " + TagMatcher.quote(name2), examples(snap, id1, id2), 0, null));
			if (combos.size() >= TOP) {
				break;
			}
		}
		return new BlueOcean(List.of(), combos, totalPairs, calculatedAt);
	}

	// 두 태그가 함께 주요 태그로 붙은 게임 중 보유자 많은 순 (통계를 낸 게임과 같은 기준)
	private static List<GameInfo> examples(Snapshot snap, long tagA, long tagB) {
		return snap.games().values().stream()
				.filter(g -> {
					Map<Long, Double> v = snap.vectors().getOrDefault(g.appId(), Map.of());
					return v.getOrDefault(tagA, 0.0) >= TagPairCalculator.MIN_WEIGHT
							&& v.getOrDefault(tagB, 0.0) >= TagPairCalculator.MIN_WEIGHT;
				})
				.sorted(Comparator.comparingLong(GameInfo::ownersMid).reversed().thenComparing(GameInfo::name))
				.limit(EXAMPLES)
				.toList();
	}
}
