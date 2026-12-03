package kr.ac.kopo.gamemarket.collect;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 목록 수집 안전장치 테스트 (DB 없이 실행)
 */
class SeedGuardTest {

	@Test
	void 평소_순위_변동은_정상() {
		// 하루 사이 새로 들어오는 게임은 페이지당 몇 % 수준
		assertFalse(GameCollectService.isSuspiciousPage(1000, 4));
		assertFalse(GameCollectService.isSuspiciousPage(1000, 62));
		assertFalse(GameCollectService.isSuspiciousPage(1000, 500));
	}

	@Test
	void 처음_보는_게임이_절반을_넘으면_응답_이상() {
		// 2026-11-12 SteamSpy 장애 때 실제로 받은 페이지
		assertTrue(GameCollectService.isSuspiciousPage(1000, 926));
		assertTrue(GameCollectService.isSuspiciousPage(88, 88));
	}

	@Test
	void 빈_페이지는_응답_이상이_아님() {
		// 빈 페이지는 목록 끝으로 따로 처리
		assertFalse(GameCollectService.isSuspiciousPage(0, 0));
	}

	@Test
	void 새_게임은_보유자_5만_이상만() {
		assertTrue(GameCollectService.isTooSmallForNew(0L));
		assertTrue(GameCollectService.isTooSmallForNew(20_000L));
		assertTrue(GameCollectService.isTooSmallForNew(null));
		assertFalse(GameCollectService.isTooSmallForNew(50_000L));
		assertFalse(GameCollectService.isTooSmallForNew(2_000_000L));
	}
}
