package kr.ac.kopo.gamemarket.collect;

import static kr.ac.kopo.gamemarket.collect.SteamParser.toInt;
import static kr.ac.kopo.gamemarket.collect.SteamParser.toLong;
import static kr.ac.kopo.gamemarket.collect.SteamParser.truncate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import kr.ac.kopo.gamemarket.game.Game;
import kr.ac.kopo.gamemarket.game.Tag;
import kr.ac.kopo.gamemarket.game.TagType;
import kr.ac.kopo.gamemarket.game.GameRepository;
import kr.ac.kopo.gamemarket.game.TagRepository;
import kr.ac.kopo.gamemarket.review.Review;
import kr.ac.kopo.gamemarket.review.ReviewRepository;

/**
 * 수집한 Steam 데이터를 DB에 저장
 * (API 호출, 대기는 CollectJob, 여기서는 저장만 - 페이지/게임 단위로 트랜잭션)
 */
@Service
public class GameCollectService {

	@Autowired
	private GameRepository gameRepository;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	// 목록 안전장치 1: 이미 받은 순위 범위의 페이지에서 처음 보는 게임이 이 비율을 넘으면 SteamSpy 응답 이상으로 봄
	// (평소 하루 사이 순위 변동으로 새로 들어오는 게임은 페이지당 몇 % 수준.
	//  2026-11-12 SteamSpy 장애 때 3페이지 1,000개 중 926개가 처음 보는 게임, 4페이지는 88개만 옴)
	static final double MAX_NEW_RATIO = 0.5;

	// 목록 안전장치 2: 새 게임은 추정 보유자 하한이 이 값 이상일 때만 추가 ("50,000 .. 100,000" 이상)
	// (장애 때 받은 새 게임 1,080개 중 745개가 "0 .. 20,000"이었음. 기존 게임의 보유자 갱신에는 적용하지 않음)
	static final long NEW_GAME_MIN_OWNERS = 50_000;

	// 리뷰는 추천, 비추천 각각 이 개수까지 (게임당 최대 100개)
	static final int REVIEWS_PER_TYPE = 50;

	/**
	 * 목록 한 페이지 저장 결과
	 * @param entries 페이지에 온 게임 수
	 * @param added 새로 추가한 게임 수
	 * @param newCount 페이지에서 처음 본 게임 수 (보유자가 적어 건너뛴 게임 포함)
	 * @param skippedSmall 보유자가 적어 추가하지 않은 새 게임 수
	 * @param suspicious 응답 이상으로 보고 아무것도 저장하지 않았는지
	 */
	public record SeedPageResult(int entries, int added, int newCount, int skippedSmall, boolean suspicious) {
	}

	/** 처음 보는 게임 비율이 기준을 넘는 페이지인지 */
	static boolean isSuspiciousPage(int entries, int newCount) {
		return entries > 0 && newCount > entries * MAX_NEW_RATIO;
	}

	/** 새 게임으로 추가하기엔 보유자가 너무 적은지 (보유자 값이 없어도 추가하지 않음) */
	static boolean isTooSmallForNew(Long ownersMin) {
		return ownersMin == null || ownersMin < NEW_GAME_MIN_OWNERS;
	}

	/**
	 * 1단계: SteamSpy 목록 한 페이지 저장 (새 게임은 추가, 기존 게임은 보유자, 리뷰, 가격 갱신)
	 * @param checkNewRatio 이미 받은 순위 범위의 페이지라 새 게임 비율을 검사할지
	 *        (목록을 처음 받거나 페이지 수를 늘려 새 범위를 받을 때는 전부 새 게임이라 검사하지 않음)
	 */
	@Transactional
	@SuppressWarnings("unchecked")
	public SeedPageResult saveSeedPage(Collection<Object> entries, boolean checkNewRatio) {
		// appid → SteamSpy 항목
		Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
		for (Object o : entries) {
			if (o instanceof Map<?, ?> m) {
				Long appId = toLong(m.get("appid"));
				if (appId != null) {
					byId.put(appId, (Map<String, Object>) m);
				}
			}
		}

		Map<Long, Game> existing = gameRepository.findAllById(byId.keySet()).stream()
				.collect(Collectors.toMap(Game::getAppId, Function.identity()));

		int newCount = byId.size() - existing.size();
		if (checkNewRatio && isSuspiciousPage(byId.size(), newCount)) {
			// 기존 게임 값도 믿을 수 없으므로 이 페이지는 통째로 저장하지 않음
			return new SeedPageResult(byId.size(), 0, newCount, 0, true);
		}

		List<Game> newGames = new ArrayList<>();
		int skippedSmall = 0;
		for (var entry : byId.entrySet()) {
			Map<String, Object> spy = entry.getValue();
			Game game = existing.get(entry.getKey());
			if (game == null) {
				String name = truncate((String) spy.get("name"), 500);
				if (name == null) {
					continue;
				}
				long[] owners = SteamParser.parseOwners((String) spy.get("owners"));
				if (isTooSmallForNew(owners != null ? owners[0] : null)) {
					skippedSmall++;
					continue;
				}
				game = new Game(entry.getKey(), name);
				newGames.add(game);
			}
			applySteamSpy(game, spy);
		}
		gameRepository.saveAll(newGames);
		return new SeedPageResult(byId.size(), newGames.size(), newCount, skippedSmall, false);
	}

	/**
	 * 2단계: 게임 상세 저장 (SteamSpy 상세 + 스토어 상세)
	 * store가 null이면(삭제, 지역 제한 게임) SteamSpy 값만 저장
	 * @return 저장한 게임 이름
	 */
	@Transactional
	@SuppressWarnings("unchecked")
	public String saveDetail(long appId, Map<String, Object> spy, Map<String, Object> store) {
		Game found = gameRepository.findById(appId).orElse(null);
		if (found == null) {
			String name = firstNonNull(store == null ? null : (String) store.get("name"), (String) spy.get("name"));
			// save()가 돌려주는 객체가 JPA가 관리하는 객체
			found = gameRepository.save(new Game(appId, name == null ? "(이름 없음 " + appId + ")" : truncate(name, 500)));
		}
		final Game game = found;

		// 기존 태그를 지우고 다시 저장 (재수집 대비)
		// flush로 삭제를 먼저 반영해야 같은 태그 재추가 시 유니크 제약에 안 걸림
		game.getGameTags().clear();
		gameRepository.flush();

		applySteamSpy(game, spy);

		// SteamSpy 유저 태그 {"Farming Sim": 7935, ...} (태그가 없으면 [] 로 옴)
		if (spy.get("tags") instanceof Map<?, ?> tags) {
			tags.forEach((name, votes) -> addTag(game, (String) name, TagType.TAG, toInt(votes)));
		}

		if (store != null) {
			applyStore(game, store);
			if (store.get("genres") instanceof List<?> genres) {
				for (Object g : genres) {
					if (g instanceof Map<?, ?> genre) {
						addTag(game, (String) genre.get("description"), TagType.GENRE, null);
					}
				}
			}
		} else if (spy.get("genre") instanceof String genreText) {
			// 스토어 정보가 없으면 SteamSpy 장르 문자열 "Indie, RPG" 사용
			for (String g : genreText.split(",")) {
				addTag(game, g, TagType.GENRE, null);
			}
		}

		// 관리 중인 엔티티라 트랜잭션 종료 시 자동 반영(변경 감지)
		game.setCollectedAt(LocalDateTime.now());
		return game.getName();
	}

	/**
	 * 현재 동시접속자 수 저장 (데이터가 없는 게임은 null로 비워 둠)
	 */
	@Transactional
	public void savePlayers(long appId, Integer players) {
		gameRepository.findById(appId).ifPresent(game -> {
			game.setCurrentPlayers(players);
			game.setPlayersCheckedAt(LocalDateTime.now());
		});
	}

	/**
	 * 리뷰 본문 저장 (기존 리뷰는 지우고 새로 저장, 리뷰가 0개여도 수집 시각은 기록해 다시 받지 않게 함)
	 * @return 저장한 리뷰 수
	 */
	@Transactional
	public int saveReviews(long appId, List<Map<String, Object>> positive, List<Map<String, Object>> negative) {
		Game game = gameRepository.findById(appId).orElse(null);
		if (game == null) {
			return 0;
		}
		reviewRepository.deleteByAppId(appId);

		List<Review> reviews = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		// Steam이 50개를 요청해도 가끔 51개를 주므로 각각 앞에서부터 REVIEWS_PER_TYPE개만
		for (Map<String, Object> r : positive.subList(0, Math.min(positive.size(), REVIEWS_PER_TYPE))) {
			addReview(reviews, seen, game, r);
		}
		for (Map<String, Object> r : negative.subList(0, Math.min(negative.size(), REVIEWS_PER_TYPE))) {
			addReview(reviews, seen, game, r);
		}
		reviewRepository.saveAll(reviews);
		game.setReviewsCollectedAt(LocalDateTime.now());
		return reviews.size();
	}

	private void addReview(List<Review> reviews, Set<Long> seen, Game game, Map<String, Object> r) {
		Long id = toLong(r.get("recommendationid"));
		String content = SteamParser.truncateBytes(SteamParser.cleanReviewText((String) r.get("review")), 4000);
		if (id == null || content == null || !seen.add(id)) {
			return; // 번호가 없거나, 본문이 비었거나(서식 태그만 있는 리뷰), 같은 리뷰가 두 번 온 경우
		}
		Integer playtime = r.get("author") instanceof Map<?, ?> author ? toInt(author.get("playtime_at_review")) : null;
		Long created = toLong(r.get("timestamp_created"));
		LocalDateTime writtenAt = created == null ? null
				: LocalDateTime.ofInstant(Instant.ofEpochSecond(created), ZoneId.systemDefault());
		reviews.add(new Review(game, id, Boolean.TRUE.equals(r.get("voted_up")), content,
				playtime, toInt(r.get("votes_up")), writtenAt));
	}

	// SteamSpy 공통 필드 (목록, 상세 응답 모두 같은 이름)
	private void applySteamSpy(Game game, Map<String, Object> spy) {
		long[] owners = SteamParser.parseOwners((String) spy.get("owners"));
		if (owners != null) {
			game.setOwnersMin(owners[0]);
			game.setOwnersMax(owners[1]);
		}
		Integer positive = toInt(spy.get("positive"));
		Integer negative = toInt(spy.get("negative"));
		if (positive != null) game.setPositiveReviews(positive);
		if (negative != null) game.setNegativeReviews(negative);

		// 스토어 상세를 받기 전까지만 SteamSpy 값 사용 (스토어 값이 더 정확)
		if (game.getCollectedAt() == null || game.getAppType() == null) {
			Integer price = toInt(spy.get("initialprice"));
			if (price != null) game.setPriceCents(price);
			game.setDeveloper(truncate((String) spy.get("developer"), 500));
			game.setPublisher(truncate((String) spy.get("publisher"), 500));
		}
	}

	@SuppressWarnings("unchecked")
	private void applyStore(Game game, Map<String, Object> store) {
		game.setAppType(truncate((String) store.get("type"), 20));

		String name = truncate((String) store.get("name"), 500);
		if (name != null) game.setName(name);

		// 가격: 무료면 0, 유료면 정가(할인 전, USD 센트)
		if (Boolean.TRUE.equals(store.get("is_free"))) {
			game.setPriceCents(0);
		} else if (store.get("price_overview") instanceof Map<?, ?> price) {
			Integer initial = toInt(price.get("initial"));
			if (initial != null) game.setPriceCents(initial);
		}

		if (store.get("short_description") instanceof String desc) {
			// &quot; 같은 HTML 엔티티를 일반 문자로
			game.setShortDescription(truncate(HtmlUtils.htmlUnescape(desc), 2000));
		}
		if (store.get("developers") instanceof List<?> devs && !devs.isEmpty()) {
			game.setDeveloper(truncate(String.join(", ", (List<String>) devs), 500));
		}
		if (store.get("publishers") instanceof List<?> pubs && !pubs.isEmpty()) {
			game.setPublisher(truncate(String.join(", ", (List<String>) pubs), 500));
		}
		if (store.get("release_date") instanceof Map<?, ?> rd) {
			game.setReleaseDate(SteamParser.parseReleaseDate((String) rd.get("date")));
		}
	}

	private void addTag(Game game, String rawName, TagType type, Integer votes) {
		String name = truncate(rawName, 100);
		if (name == null) {
			return;
		}
		// 같은 게임에 같은 태그 중복 방지
		boolean duplicated = game.getGameTags().stream()
				.anyMatch(gt -> gt.getTag().getName().equals(name) && gt.getTag().getTagType() == type);
		if (duplicated) {
			return;
		}
		Tag tag = tagRepository.findByNameAndTagType(name, type)
				.orElseGet(() -> tagRepository.save(new Tag(name, type)));
		game.addTag(tag, votes);
	}

	private static String firstNonNull(String a, String b) {
		return a != null ? a : b;
	}
}
