package kr.ac.kopo.gamemarket.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 플레이어 니즈 리뷰 작성 시기 (최근 1년, 1~3년, 3년 넘음)
 */
class ReviewAgeTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 24, 12, 0);

	private static ReviewText written(LocalDateTime at) {
		return new ReviewText(1, true, "Relaxing farming game.", at);
	}

	@Test
	void 작성_시기를_세_구간으로_나눔() {
		ReviewAge age = ReviewAge.of(List.of(
				written(NOW.minusMonths(2)),
				written(NOW.minusYears(1)),               // 정확히 1년 전은 최근 1년
				written(NOW.minusYears(2)),
				written(NOW.minusYears(3)),               // 정확히 3년 전은 1~3년
				written(NOW.minusYears(3).minusDays(1)),
				written(NOW.minusYears(8))), NOW);
		assertEquals(2, age.recent());
		assertEquals(2, age.middle());
		assertEquals(2, age.old());
		assertEquals(6, age.total());
		assertEquals(1.0 / 3, age.oldRate(), 1e-9);
		assertTrue(age.oldWarning()); // 3년 넘음 33%는 안내 기준 30% 이상
	}

	@Test
	void 작성일_모르는_리뷰와_체크리스트_리뷰는_세지_않음() {
		ReviewAge age = ReviewAge.of(List.of(
				written(null),
				new ReviewText(1, true, "☑ Potato ☐ Ask NASA", NOW.minusYears(5)),
				written(NOW.minusMonths(1))), NOW);
		assertEquals(1, age.total());
		assertEquals(1.0, age.recentRate(), 1e-9);
		assertFalse(age.oldWarning());
	}

	@Test
	void 리뷰가_없으면_비율_0이고_안내도_없음() {
		ReviewAge age = ReviewAge.of(List.of(), NOW);
		assertEquals(0, age.total());
		assertEquals(0, age.oldRate(), 1e-9);
		assertFalse(age.oldWarning());
	}
}
