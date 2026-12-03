package kr.ac.kopo.gamemarket.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 키워드 한글 사전 테스트 (resources/review/keywords-ko.tsv, DB 없이 실행)
 */
class KeywordDictionaryTest {

	private final KeywordDictionary dictionary = new KeywordDictionary();

	@Test
	void 사전_읽기() {
		assertTrue(dictionary.size() > 500);
	}

	@Test
	void 복수형_대소문자_상관없이_찾기() {
		assertEquals("버그", dictionary.korean("bug"));
		assertEquals("버그", dictionary.korean("Bugs"));
		assertEquals("앞서 해보기", dictionary.korean("early access"));
		assertEquals("카드 뽑기", dictionary.korean("draw")); // 게임 맥락의 뜻
	}

	@Test
	void 분야() {
		assertEquals(NeedCategory.BUGS, dictionary.category("crashes"));
		assertEquals(NeedCategory.PRICE, dictionary.category("money"));
		assertEquals(NeedCategory.DEV, dictionary.category("early access"));
		// 사전에 없는 두 단어 구절은 단어로 찾음
		assertEquals(NeedCategory.BUGS, dictionary.category("constant crashes"));
		// 없으면 기타
		assertEquals(NeedCategory.OTHER, dictionary.category("qwertyuiop"));
	}

	@Test
	void 없는_키워드는_null() {
		assertNull(dictionary.korean("qwertyuiop"));
		assertNull(dictionary.korean(null));
	}
}
