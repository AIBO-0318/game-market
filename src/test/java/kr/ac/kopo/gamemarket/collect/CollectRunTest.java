package kr.ac.kopo.gamemarket.collect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/**
 * 자동 수집 기록 표시 문장 테스트 (DB 없이 실행)
 */
class CollectRunTest {

	@Test
	void 관리자_화면_표시() {
		LocalDateTime start = LocalDateTime.of(2026, 11, 17, 3, 0, 0);
		LocalDateTime end = LocalDateTime.of(2026, 11, 17, 3, 58, 12);
		assertEquals("11-17 03:00:00 ~ 11-17 03:58:12  완료 (목록 10페이지)",
				new CollectRun(start, end, "완료", "완료 (목록 10페이지)", false).toText());
		assertEquals("11-17 03:00:00 ~ 11-17 03:58:12  완료 (목록 10페이지)  (버튼으로 실행)",
				new CollectRun(start, end, "완료", "완료 (목록 10페이지)", true).toText());
		// 건너뜀은 시작과 끝이 같아 시각 하나만
		assertEquals("11-17 03:00:00  건너뜀 (다른 수집 작업이 실행 중)",
				new CollectRun(start, start, "건너뜀", "건너뜀 (다른 수집 작업이 실행 중)", false).toText());
		// 1000자 넘는 결과는 잘라서 저장
		assertEquals(1000, new CollectRun(start, end, "실패", "x".repeat(1200), false).getResult().length());
	}
}
