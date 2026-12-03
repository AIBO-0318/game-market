package kr.ac.kopo.gamemarket.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 게임 페이지 한국어 설명 (REV-006) 테스트 (DB, 네트워크 없이 실행)
 */
class GameDescriptionTest {

	@Test
	void 한글이_있을_때만_한국어_설명으로_저장() {
		// Steam이 실제로 준 값 (Palworld는 한국어, Stardew Valley는 한국어 설명이 없어 영어를 그대로 줌)
		assertEquals("드넓은 세계에 서식하는 신비한 생물 \"팰\"을 수집하여",
				GameDescriptionService.koreanOrNull("  드넓은 세계에 서식하는 신비한 생물 &quot;팰&quot;을 수집하여 "));
		assertNull(GameDescriptionService.koreanOrNull(
				"You've inherited your grandfather's old farm plot in Stardew Valley."));
		assertNull(GameDescriptionService.koreanOrNull(null));
		assertNull(GameDescriptionService.koreanOrNull("   "));
	}

	@Test
	void 한글_음절과_길이_제한() {
		assertTrue(GameDescriptionService.hasHangul("포커 로그라이크 게임. Balatro는"));
		assertFalse(GameDescriptionService.hasHangul("ポーカー ローグライク")); // 일본어만
		assertFalse(GameDescriptionService.hasHangul("Dig, fight, explore, build!"));

		String longText = "가".repeat(GameDescriptionService.MAX_LENGTH + 50);
		assertEquals(GameDescriptionService.MAX_LENGTH, GameDescriptionService.koreanOrNull(longText).length());
	}

	@Test
	void 받기에_실패하면_10분_동안_쉼() {
		long now = 1_000_000_000L;
		assertTrue(GameDescriptionService.canFetch(now, 0));                                       // 실패한 적 없음
		assertFalse(GameDescriptionService.canFetch(now, now - 60_000));                           // 1분 전 실패
		assertTrue(GameDescriptionService.canFetch(now, now - GameDescriptionService.FAIL_RETRY_MS)); // 10분 지남
	}
}
