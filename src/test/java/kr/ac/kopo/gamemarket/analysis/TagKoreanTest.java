package kr.ac.kopo.gamemarket.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.kopo.gamemarket.analysis.GameDataCache.TagInfo;
import kr.ac.kopo.gamemarket.game.TagType;

/**
 * 태그 한글 이름 사전 테스트 (tag-ko.tsv)
 */
class TagKoreanTest {

	@Test
	void 한글_이름_표시() {
		assertEquals("블랙 코미디", TagKorean.of("Dark Humor"));
		assertEquals("블랙 코미디 (Dark Humor)", TagKorean.label("Dark Humor"));
		assertEquals("협동 캠페인 (Co-op Campaign)", TagKorean.label("Co-op Campaign"));
		// 영어 그대로 쓰는 태그는 사전에 없고 이름 그대로
		assertNull(TagKorean.of("RPG"));
		assertEquals("RPG", TagKorean.label("RPG"));
		assertEquals("FPS", new Fmt().tag("FPS"));
	}

	@Test
	void 사전_파일_형식() {
		assertTrue(TagKorean.all().size() > 400, "tag-ko.tsv를 읽지 못함");
		TagKorean.all().forEach((en, ko) -> {
			assertFalse(ko.isBlank(), en);
			assertFalse(ko.contains("·"), en); // 가운뎃점 금지
		});
	}

	@Test
	void 한글_태그_이름으로_검색() {
		List<TagInfo> tags = List.of(
				new TagInfo(1, "Dark Humor", TagType.TAG),
				new TagInfo(2, "Level Editor", TagType.TAG),
				new TagInfo(3, "Comedy", TagType.TAG),
				new TagInfo(4, "Funny", TagType.TAG));
		assertEquals(Set.of(1L), TagMatcher.match("블랙 코미디", tags));
		assertEquals(Set.of(1L), TagMatcher.match("블랙코미디", tags));        // 띄어쓰기 무시
		assertEquals(Set.of(1L, 2L), TagMatcher.match("블랙 코미디, 레벨 에디터", tags));
		assertEquals(Set.of(3L, 4L), TagMatcher.match("코미디", tags));         // 기존 한글 사전 그대로
		// 쉼표 없이 이어 써도 긴 말부터 찾음 (블랙 코미디 안의 "코미디"는 다시 걸리지 않음)
		assertEquals(Set.of(1L, 2L), TagMatcher.match("블랙 코미디 레벨 에디터", tags));
	}

	@Test
	void 긴_한글_이름_우선() {
		List<TagInfo> tags = List.of(
				new TagInfo(1, "City Builder", TagType.TAG),
				new TagInfo(2, "Building", TagType.TAG),
				new TagInfo(3, "Base-Building", TagType.TAG),
				new TagInfo(4, "Simulation", TagType.TAG),
				new TagInfo(5, "Space Sim", TagType.TAG),
				new TagInfo(6, "Space", TagType.TAG),
				new TagInfo(7, "Farming Sim", TagType.TAG),
				new TagInfo(8, "Bullet Heaven", TagType.TAG));
		assertEquals(Set.of(1L), TagMatcher.match("도시 건설", tags));          // 건설(Building 등)은 안 걸림
		assertEquals(Set.of(2L, 1L, 3L), TagMatcher.match("건설", tags));       // 한 단어면 사전대로
		assertEquals(Set.of(3L), TagMatcher.match("기지", tags));               // Base-Building (하이픈 표기)
		assertEquals(Set.of(5L), TagMatcher.match("우주 시뮬레이션", tags));
		assertEquals(Set.of(7L, 4L), TagMatcher.match("농장 시뮬", tags));      // 줄임말
		assertEquals(Set.of(8L), TagMatcher.match("뱀서라이크", tags));
		assertTrue(TagMatcher.suggest("레벨에디트", List.of()).contains("레벨 에디터"));
	}
}
