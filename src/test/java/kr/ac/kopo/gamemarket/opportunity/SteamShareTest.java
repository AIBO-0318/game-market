package kr.ac.kopo.gamemarket.opportunity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * 블루오션 조합의 Steam 전체 게임 수 보완 (OPP-005) 테스트 (DB, 네트워크 없이 실행)
 */
class SteamShareTest {

	@Test
	void SteamSpy와_스토어의_태그_표기_차이를_없앰() {
		assertEquals(SteamShareService.norm("Roguelike"), SteamShareService.norm("Rogue-like"));
		assertEquals("farmingsim", SteamShareService.norm("Farming Sim"));
		assertEquals("4x", SteamShareService.norm("4X"));
		assertEquals("", SteamShareService.norm(null));
	}

	@Test
	void 두_태그가_붙어_있기만_하면_가중치와_상관없이_셈() {
		// 태그 1 Farming, 2 Cute, 3 기타
		Map<Long, Map<Long, Double>> vectors = Map.of(
				10L, Map.of(1L, 1.0, 2L, 0.9),   // 둘 다 주요 태그
				11L, Map.of(1L, 1.0, 2L, 0.1),   // Cute는 주요 태그가 아님 (그래도 셈)
				12L, Map.of(1L, 1.0, 3L, 0.8),   // Cute 없음
				13L, Map.of(2L, 1.0));           // Farming 없음
		assertEquals(2, SteamShareService.countTopGames(vectors, 1, 2));
		assertEquals(2, SteamShareService.countTopGames(vectors, 2, 1));
		assertEquals(0, SteamShareService.countTopGames(vectors, 3, 2));
	}

	@Test
	void 상위권_비율() {
		BlueOcean.Combo c = combo().withSteam(9, 258);
		assertEquals(9, c.topGames());
		assertEquals(3.49, c.topShare(), 0.01);

		// Steam 수를 모르면 비율도 없음
		assertNull(combo().topShare());
		assertNull(combo().withSteam(3, 0).topShare());

		// Steam 검색은 판매 중지 게임을 빼고 세므로 수집 게임이 더 많아도 100%까지만
		assertEquals(100.0, combo().withSteam(12, 10).topShare(), 0.001);
	}

	@Test
	void 평균_비율은_Steam_전체_게임_수가_있을_때만() {
		BlueOcean bo = new BlueOcean(List.of(), List.of(combo()), 12_597, null);
		assertNull(bo.topShareAll());
		assertEquals(5.39, bo.withSteam(bo.combos(), 10_277, 190_818).topShareAll(), 0.01);
	}

	@Test
	void Steam에서_새로_받을지() {
		LocalDateTime now = LocalDateTime.of(2026, 12, 4, 14, 0);
		long ms = 1_000_000_000L;
		long deadline = ms + 6_000;
		// 30일 안에 받은 값은 그대로 씀 (11-18에 받은 값이 12-04 발표 날에도 유효)
		assertFalse(SteamShareService.needFetch(LocalDateTime.of(2026, 11, 18, 10, 0), now, ms, deadline, 0));
		// 없거나 30일이 지났으면 받음
		assertTrue(SteamShareService.needFetch(null, now, ms, deadline, 0));
		assertTrue(SteamShareService.needFetch(now.minusDays(31), now, ms, deadline, 0));
		// 이 화면에서 쓸 시간을 다 썼으면 받지 않음
		assertFalse(SteamShareService.needFetch(null, now, deadline + 1, deadline, 0));
		// 최근 10분 안에 실패했으면 받지 않고, 10분이 지나면 다시 시도
		assertFalse(SteamShareService.needFetch(null, now, ms, deadline, ms - 60_000));
		assertTrue(SteamShareService.needFetch(null, now, ms, deadline, ms - SteamShareService.FAIL_RETRY_MS));
	}

	@Test
	void Steam_수가_0이면_비율을_내지_않음() {
		// 화면은 비율이 있을 때만 숫자를 보여 주므로 "null%"가 나오지 않음
		assertNull(combo().withSteam(5, 0).topShare());
	}

	private static BlueOcean.Combo combo() {
		return new BlueOcean.Combo(1, "Farming", 2, "Cute", 5, 750_000, 92.3, 99, 6, true, "농장 경영, \"Cute\"",
				List.of(), 0, null);
	}
}
