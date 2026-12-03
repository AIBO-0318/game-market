package kr.ac.kopo.gamemarket.collect;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/**
 * Steam 응답 변환 테스트 (DB 없이 실행)
 */
class SteamParserTest {

	@Test
	void 출시일_여러_형식() {
		assertEquals(LocalDate.of(2016, 2, 26), SteamParser.parseReleaseDate("Feb 26, 2016"));
		assertEquals(LocalDate.of(2016, 2, 26), SteamParser.parseReleaseDate("26 Feb, 2016"));
		assertEquals(LocalDate.of(2023, 9, 5), SteamParser.parseReleaseDate("Sep 5, 2023"));
		assertEquals(LocalDate.of(2024, 3, 1), SteamParser.parseReleaseDate("Mar 2024"));
		assertEquals(LocalDate.of(2025, 1, 1), SteamParser.parseReleaseDate("2025"));
	}

	@Test
	void 날짜가_아닌_출시일은_null() {
		assertNull(SteamParser.parseReleaseDate("Coming soon"));
		assertNull(SteamParser.parseReleaseDate("To be announced"));
		assertNull(SteamParser.parseReleaseDate("Q1 2026"));
		assertNull(SteamParser.parseReleaseDate(""));
		assertNull(SteamParser.parseReleaseDate(null));
	}

	@Test
	void 보유자_범위() {
		assertArrayEquals(new long[] { 1_000_000, 2_000_000 }, SteamParser.parseOwners("1,000,000 .. 2,000,000"));
		assertArrayEquals(new long[] { 0, 20_000 }, SteamParser.parseOwners("0 .. 20,000"));
		assertNull(SteamParser.parseOwners("unknown"));
	}

	@Test
	void 숫자_변환() {
		assertEquals(999L, SteamParser.toLong("999"));
		assertEquals(1499L, SteamParser.toLong(1499));
		assertNull(SteamParser.toLong(""));
		assertNull(SteamParser.toLong("abc"));
		assertEquals("abc", SteamParser.truncate("  abcdef ", 3));
		assertNull(SteamParser.truncate("   ", 10));
	}

	@Test
	void 리뷰_본문_정리() {
		assertEquals("Great game! 10/10 see here",
				SteamParser.cleanReviewText("[h1]Great game![/h1]\n\n[b]10/10[/b] [url=https://x.com]see here[/url]"));
		assertEquals("[ ] item", SteamParser.cleanReviewText("[ ] item")); // 서식 태그가 아닌 대괄호는 그대로
		assertNull(SteamParser.cleanReviewText(" [b][/b] "));
	}

	@Test
	void 바이트_기준_자르기() {
		assertEquals("abc", SteamParser.truncateBytes("abcdef", 3));
		assertEquals("가", SteamParser.truncateBytes("가나", 5));    // 한글 3바이트
		assertEquals("a", SteamParser.truncateBytes("a😀", 4));      // 이모지 4바이트는 반으로 자르지 않음
		assertEquals("a😀", SteamParser.truncateBytes("a😀", 5));
	}
}
