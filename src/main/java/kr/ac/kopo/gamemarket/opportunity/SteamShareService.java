package kr.ac.kopo.gamemarket.opportunity;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import kr.ac.kopo.gamemarket.analysis.GameDataCache;
import kr.ac.kopo.gamemarket.analysis.GameDataCache.Snapshot;
import kr.ac.kopo.gamemarket.collect.SteamApiClient;

/**
 * 블루오션 조합의 Steam 전체 게임 수 (OPP-005)
 *
 * 기회 점수의 게임 수(공급)는 수집한 보유자 상위권 게임(약 1만 개) 안에서 센 값이라,
 * Steam 전체에는 같은 조합의 게임이 훨씬 많을 수 있음
 * (2026-11-18 확인: Farming + Cute는 수집 게임 9개, Steam 전체 258개)
 * 그래서 화면에 보이는 조합만 Steam 스토어 검색으로 전체 게임 수를 받아 "Steam 전체 중 상위권 비율"을 같이 보여 줌
 *
 * 받은 값은 GM_STEAM_PAIR_COUNT에 30일 동안 저장해 다시 씀 (인터넷이 안 될 때도 저장된 값은 보임)
 * 받기에 실패하면 10분 동안은 다시 부르지 않아 인터넷이 끊겨도 화면이 느려지지 않음
 * 화면 하나에서 새로 받는 데는 최대 6초만 쓰고, 못 받은 조합은 "-"로 두었다가 다음에 볼 때 받음
 */
@Service
public class SteamShareService {

	private static final Logger log = LoggerFactory.getLogger(SteamShareService.class);

	// 저장한 값을 다시 쓰는 기간 (Steam 전체 게임 수는 천천히 바뀜, 2026-11-18에 7일 → 30일:
	//  7일이면 12-04 발표 날 11-18에 받은 값이 모두 만료되어 화면마다 Steam을 다시 부름)
	static final Duration MAX_AGE = Duration.ofDays(30);
	static final long BUDGET_MS = 6_000;                  // 화면 하나에서 새로 받는 데 쓸 최대 시간
	static final long INTERVAL_MS = 300;                  // 스토어 검색 호출 간격
	static final long TAG_RETRY_MS = 10 * 60_000;         // 태그 목록을 못 받았으면 10분 뒤 다시 시도
	// 스토어 검색이 실패하면(인터넷 끊김, Steam 장애) 10분 동안 부르지 않고 저장된 값만 씀
	// (없으면 화면을 열 때마다 연결 시간 초과를 기다려 6초 넘게 느려짐)
	static final long FAIL_RETRY_MS = 10 * 60_000;
	static final long ALL_GAMES = 0;                      // Steam 전체 게임 수 행의 태그 id (0, 0)

	@Autowired
	private SteamApiClient steamApiClient;

	@Autowired
	private SteamPairCountRepository steamPairCountRepository;

	@Autowired
	private GameDataCache cache;

	// 태그 이름(비교용으로 정리한 것) → Steam 태그 번호, 처음 쓸 때 한 번 받음
	private volatile Map<String, Integer> steamTagIds;
	private volatile long tagLoadFailedAt;
	private volatile long fetchFailedAt;
	private long lastCallAt;

	/**
	 * 블루오션 조합마다 수집 게임 수와 Steam 전체 게임 수를 붙임 (트랜잭션 밖에서 호출, 저장은 저장소가 따로 처리)
	 */
	public BlueOcean attach(BlueOcean bo) {
		if (bo.empty()) {
			return bo;
		}
		Snapshot snap = cache.get();
		long deadline = System.currentTimeMillis() + BUDGET_MS;

		List<BlueOcean.Combo> combos = new ArrayList<>();
		for (BlueOcean.Combo c : bo.combos()) {
			int top = countTopGames(snap.vectors(), c.baseTagId(), c.addTagId());
			Integer steam = steamGames(c.baseTagId(), c.baseTag(), c.addTagId(), c.addTag(), deadline);
			combos.add(c.withSteam(top, steam));
		}
		Integer steamAll = steamGames(ALL_GAMES, null, ALL_GAMES, null, deadline);
		return bo.withSteam(combos, snap.games().size(), steamAll);
	}

	// 두 태그가 모두 붙어 있는 수집 게임 수 (가중치와 상관없이, Steam 스토어 검색과 같은 기준)
	static int countTopGames(Map<Long, Map<Long, Double>> vectors, long tagA, long tagB) {
		int count = 0;
		for (Map<Long, Double> v : vectors.values()) {
			if (v.containsKey(tagA) && v.containsKey(tagB)) {
				count++;
			}
		}
		return count;
	}

	// 저장된 값이 30일 안이면 그대로, 아니면 Steam에서 다시 받음 (실패하면 오래된 값이라도 씀)
	private Integer steamGames(long idA, String nameA, long idB, String nameB, long deadline) {
		long tag1 = Math.min(idA, idB);
		long tag2 = Math.max(idA, idB);
		SteamPairCount row = steamPairCountRepository.findByTag1IdAndTag2Id(tag1, tag2).orElse(null);
		Integer saved = row == null ? null : row.getSteamGames();
		LocalDateTime now = LocalDateTime.now();
		if (!needFetch(row == null ? null : row.getCheckedAt(), now, System.currentTimeMillis(), deadline, fetchFailedAt)) {
			return saved;
		}

		List<Integer> steamIds = new ArrayList<>();
		if (idA != ALL_GAMES) {
			Integer a = steamTagId(nameA);
			Integer b = steamTagId(nameB);
			if (a == null || b == null) {
				return saved; // Steam에서 없어진 태그 (SteamSpy에만 남은 옛 태그 등)
			}
			steamIds.add(a);
			steamIds.add(b);
		}

		Integer count;
		try {
			count = fetch(steamIds);
		} catch (RuntimeException e) {
			// 인터넷이 안 되거나 Steam 응답이 이상해도 화면은 그대로 보여 주고, 10분 동안은 다시 부르지 않음
			fetchFailedAt = System.currentTimeMillis();
			log.warn("Steam 전체 게임 수 받기 실패 ({} + {}), {}분 동안 저장된 값만 사용: {}", nameA, nameB,
					FAIL_RETRY_MS / 60_000, e.getMessage());
			return saved;
		}
		if (count == null) {
			return saved;
		}
		try {
			if (row == null) {
				row = new SteamPairCount(tag1, tag2, count, now);
			} else {
				row.update(count, now);
			}
			steamPairCountRepository.save(row);
		} catch (RuntimeException e) {
			// 같은 조합을 다른 요청이 먼저 저장한 경우 등 (받은 값은 그대로 보여 줌)
			log.warn("Steam 전체 게임 수 저장 실패 ({} + {}): {}", nameA, nameB, e.getMessage());
		}
		return count;
	}

	/**
	 * Steam에서 새로 받아야 하는지
	 * @param checkedAt 저장된 값을 받은 시각 (없으면 null)
	 * @param deadline 이 화면에서 새로 받는 데 쓸 수 있는 마지막 시각 (밀리초)
	 * @param failedAt 마지막으로 받기에 실패한 시각 (밀리초, 없으면 0)
	 */
	static boolean needFetch(LocalDateTime checkedAt, LocalDateTime now, long nowMillis, long deadline, long failedAt) {
		if (checkedAt != null && checkedAt.isAfter(now.minus(MAX_AGE))) {
			return false; // 30일 안에 받은 값
		}
		if (nowMillis > deadline) {
			return false; // 이 화면에서 쓸 시간을 다 씀
		}
		return failedAt == 0 || nowMillis - failedAt >= FAIL_RETRY_MS; // 최근에 실패했으면 쉼
	}

	// 스토어 검색 호출 (여러 사용자가 동시에 봐도 0.3초 간격)
	private synchronized Integer fetch(List<Integer> steamIds) {
		long wait = lastCallAt + INTERVAL_MS - System.currentTimeMillis();
		if (wait > 0) {
			try {
				Thread.sleep(wait);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return null;
			}
		}
		try {
			return steamApiClient.countStoreGames(steamIds);
		} finally {
			lastCallAt = System.currentTimeMillis();
		}
	}

	private Integer steamTagId(String tagName) {
		Map<String, Integer> ids = steamTagIds;
		if (ids == null) {
			if (System.currentTimeMillis() - tagLoadFailedAt < TAG_RETRY_MS) {
				return null;
			}
			try {
				Map<String, Integer> loaded = new HashMap<>();
				steamApiClient.getStoreTagIds().forEach((name, id) -> loaded.put(norm(name), id));
				if (loaded.isEmpty()) {
					throw new IllegalStateException("빈 태그 목록");
				}
				steamTagIds = ids = loaded;
			} catch (RuntimeException e) {
				tagLoadFailedAt = System.currentTimeMillis();
				log.warn("Steam 태그 목록 받기 실패: {}", e.getMessage());
				return null;
			}
		}
		return ids.get(norm(tagName));
	}

	// SteamSpy와 스토어의 태그 표기 차이("Rogue-like"와 "Roguelike" 등)를 없애려고 영문자, 숫자만 소문자로 비교
	static String norm(String tagName) {
		return tagName == null ? "" : tagName.toLowerCase(Locale.ROOT).replaceAll("[^0-9a-z]", "");
	}
}
