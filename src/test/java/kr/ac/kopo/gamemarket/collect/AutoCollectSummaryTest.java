package kr.ac.kopo.gamemarket.collect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/**
 * 새벽 자동 수집 기록의 목록 갱신 결과 문구 (실패 이유와 아침 다시 시도 결과가 남는지)
 */
class AutoCollectSummaryTest {

	@Test
	void 한_번에_성공() {
		assertEquals("목록 10페이지", CollectJob.seedSummary(10, "", null));
		assertEquals("목록 10페이지 ([3, 4]페이지 건너뜀)", CollectJob.seedSummary(10, " ([3, 4]페이지 건너뜀)", null));
	}

	@Test
	void 실패하면_이유를_남김() {
		assertEquals("목록 갱신 실패 (HTTP 503)", CollectJob.seedSummary(null, "", "HTTP 503"));
	}

	@Test
	void 아침_다시_시도_결과() {
		assertEquals("07:30 목록 갱신 다시 시도 성공 (목록 10페이지, 태그 조합 12598개)",
				CollectJob.seedRetryNote("07:30", 10, "", 12598, null));
		assertEquals("07:30 목록 갱신 다시 시도 성공 (목록 8페이지 ([2, 3]페이지 건너뜀))",
				CollectJob.seedRetryNote("07:30", 8, " ([2, 3]페이지 건너뜀)", null, null));
		assertEquals("07:30 목록 갱신 다시 시도 실패 (연결 시간 초과)",
				CollectJob.seedRetryNote("07:30", null, "", null, "연결 시간 초과"));
	}

	@Test
	void 다시_시도_결과는_새벽_기록_뒤에_덧붙임() {
		LocalDateTime t = LocalDateTime.of(2026, 11, 24, 3, 0);
		CollectRun run = new CollectRun(t, t.plusHours(2), "완료", "완료 (목록 갱신 실패 (HTTP 503), 오류 3건)", false);
		run.appendResult(" / 07:30 목록 갱신 다시 시도 성공 (목록 10페이지)");
		assertEquals("완료 (목록 갱신 실패 (HTTP 503), 오류 3건) / 07:30 목록 갱신 다시 시도 성공 (목록 10페이지)", run.getResult());

		// 1000자를 넘으면 자름 (GM_COLLECT_RUN.result 길이)
		run.appendResult("x".repeat(2000));
		assertEquals(1000, run.getResult().length());
	}
}
