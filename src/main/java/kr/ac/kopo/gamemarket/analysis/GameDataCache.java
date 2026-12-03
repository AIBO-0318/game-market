package kr.ac.kopo.gamemarket.analysis;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.ac.kopo.gamemarket.game.Game;
import kr.ac.kopo.gamemarket.game.GameRepository;
import kr.ac.kopo.gamemarket.game.GameTagRepository;
import kr.ac.kopo.gamemarket.game.Tag;
import kr.ac.kopo.gamemarket.game.TagRepository;
import kr.ac.kopo.gamemarket.game.TagType;

/**
 * 분석용 데이터 메모리 캐시
 *
 * 검색할 때마다 수천 개 게임의 태그를 DB에서 읽지 않도록 한 번 읽어서 보관하고,
 * 수집으로 게임/태그 수가 바뀌면 다음 요청 때 다시 읽음
 *
 * 태그 벡터: 게임마다 {태그 id: 가중치}
 *  - 유저 태그 가중치 = 투표수 / 그 게임의 최대 투표수 (0~1, 가장 많이 붙은 태그가 1)
 *  - 장르, 투표수 없는 태그 = 0.5
 */
@Component
public class GameDataCache {

	private static final Logger log = LoggerFactory.getLogger(GameDataCache.class);

	private static final double DEFAULT_WEIGHT = 0.5;

	public record TagInfo(long id, String name, TagType type) {
	}

	public record Snapshot(
			Map<Long, GameInfo> games,                 // appId → 게임
			Map<Long, TagInfo> tags,                   // tagId → 태그
			Map<Long, Map<Long, Double>> vectors,      // appId → {tagId: 가중치}
			Map<Long, Double> norms,                   // appId → 벡터 크기 (코사인 유사도 분모)
			LocalDateTime loadedAt) {
	}

	@Autowired
	private GameRepository gameRepository;

	@Autowired
	private GameTagRepository gameTagRepository;

	@Autowired
	private TagRepository tagRepository;

	private volatile Snapshot snapshot;
	private long loadedVersion = -1;

	/**
	 * 다음 요청 때 다시 읽게 함 (수집 작업이 끝났을 때 호출)
	 */
	public synchronized void invalidate() {
		snapshot = null;
	}

	/**
	 * 최신 데이터 (바뀐 게 없으면 캐시 그대로)
	 */
	@Transactional(readOnly = true)
	public synchronized Snapshot get() {
		long version = gameRepository.countByCollectedAtIsNotNullAndAppType("game") * 1_000_000L
				+ gameTagRepository.count();
		if (snapshot == null || version != loadedVersion) {
			snapshot = load();
			loadedVersion = version;
		}
		return snapshot;
	}

	private Snapshot load() {
		long start = System.currentTimeMillis();

		Map<Long, GameInfo> games = new LinkedHashMap<>();
		for (Game g : gameRepository.findAnalyzableGames()) {
			String text = (g.getName() + " " + (g.getShortDescription() == null ? "" : g.getShortDescription())).toLowerCase();
			games.put(g.getAppId(), new GameInfo(g.getAppId(), g.getName(), g.getReleaseDate(),
					nz(g.getPriceCents()), nz(g.getOwnersMin()), nz(g.getOwnersMax()),
					nz(g.getPositiveReviews()), nz(g.getNegativeReviews()), g.getCurrentPlayers(), g.getDeveloper(),
					g.getPublisher(), text));
		}

		Map<Long, TagInfo> tags = new HashMap<>();
		for (Tag t : tagRepository.findAll()) {
			tags.put(t.getId(), new TagInfo(t.getId(), t.getName(), t.getTagType()));
		}

		// 게임별 원래 투표수 모으기
		Map<Long, Map<Long, Integer>> votes = new HashMap<>();
		for (Object[] row : gameTagRepository.findVectorRows()) {
			long appId = (Long) row[0];
			long tagId = (Long) row[1];
			Integer v = (Integer) row[2];
			votes.computeIfAbsent(appId, k -> new HashMap<>()).put(tagId, v);
		}

		// 가중치로 변환 + 벡터 크기 계산
		Map<Long, Map<Long, Double>> vectors = new HashMap<>();
		Map<Long, Double> norms = new HashMap<>();
		votes.forEach((appId, tagVotes) -> {
			int max = tagVotes.values().stream().filter(v -> v != null).mapToInt(Integer::intValue).max().orElse(0);
			Map<Long, Double> vector = new HashMap<>();
			double sumSq = 0;
			for (var e : tagVotes.entrySet()) {
				TagInfo tag = tags.get(e.getKey());
				boolean useVotes = tag != null && tag.type() == TagType.TAG && e.getValue() != null && max > 0;
				double w = useVotes ? (double) e.getValue() / max : DEFAULT_WEIGHT;
				vector.put(e.getKey(), w);
				sumSq += w * w;
			}
			vectors.put(appId, vector);
			norms.put(appId, Math.sqrt(sumSq));
		});

		log.info("분석 데이터 로드: 게임 {}개, 태그 {}개 ({}ms)", games.size(), tags.size(),
				System.currentTimeMillis() - start);
		return new Snapshot(games, tags, vectors, norms, LocalDateTime.now());
	}

	private static int nz(Integer v) {
		return v == null ? 0 : v;
	}

	private static long nz(Long v) {
		return v == null ? 0 : v;
	}
}
