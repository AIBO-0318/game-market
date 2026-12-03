package kr.ac.kopo.gamemarket.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Background;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Example;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Keyword;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Result;

/**
 * 리뷰 키워드 추출 테스트 (DB 없이 실행)
 */
class ReviewKeywordExtractorTest {

	@Test
	void 단어와_두_단어_구절() {
		Map<String, String> terms = ReviewKeywordExtractor.terms("The open world is HUGE, but the bugs ruin it.");
		// 불용어(the, is, but, it) 제외, 소문자, 복수형은 단수 키로
		assertTrue(terms.containsKey("open world"));
		assertTrue(terms.containsKey("huge"));
		assertTrue(terms.containsKey("bug"));
		assertEquals("bugs", terms.get("bug")); // 화면 표기는 원래 형태
		assertFalse(terms.containsKey("the"));
		// 쉼표를 넘어 구절을 만들지 않음
		assertFalse(terms.containsKey("huge bug"));
		// 불용어가 끼면 구절을 끊음 (world is huge → world huge 아님)
		assertFalse(terms.containsKey("world huge"));
	}

	@Test
	void 축약형_소유격_불용어_처리() {
		Map<String, String> terms = ReviewKeywordExtractor.terms("I don't like the game's co-op. Always crashing!");
		assertFalse(terms.containsKey("don't"));
		assertFalse(terms.containsKey("game"));
		assertFalse(terms.containsKey("alway")); // always가 복수형 규칙으로 줄어도 불용어로 걸러짐
		assertTrue(terms.containsKey("co-op"));
		assertTrue(terms.containsKey("crashing"));
	}

	@Test
	void 복수형_묶기() {
		assertEquals("enemy", ReviewKeywordExtractor.normalize("enemies"));
		assertEquals("bug", ReviewKeywordExtractor.normalize("bugs"));
		assertEquals("boss", ReviewKeywordExtractor.normalize("boss"));
		assertEquals("bonus", ReviewKeywordExtractor.normalize("bonus"));
		assertEquals("class", ReviewKeywordExtractor.normalize("classes"));
		assertEquals("crash", ReviewKeywordExtractor.normalize("crashes"));
		assertEquals("match", ReviewKeywordExtractor.normalize("matches"));
	}

	@Test
	void 추천과_비추천에서_특히_많이_나온_키워드() {
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			long appId = i % 4; // 게임 4개
			reviews.add(new ReviewText(appId, true, "Relaxing. Farming with cute animals. The crops grow."));
			reviews.add(new ReviewText(appId, false, "Too much grind. So tedious. The crops grow."));
		}
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10);

		assertEquals(20, result.positiveReviews());
		assertEquals(20, result.negativeReviews());
		assertEquals(4, result.gameCount());
		List<String> positive = result.positive().stream().map(Keyword::term).toList();
		List<String> negative = result.negative().stream().map(Keyword::term).toList();
		assertTrue(positive.contains("relaxing"));
		assertTrue(negative.contains("tedious"));
		assertTrue(negative.contains("grind"));
		// 양쪽에 똑같이 나온 소재 단어는 어느 쪽에도 없음
		assertFalse(positive.contains("crops"));
		assertFalse(negative.contains("crops"));
		// 대부분 구절로 쓰인 단어는 구절만 (cute, animals → cute animals)
		assertTrue(positive.contains("cute animals"));
		assertFalse(positive.contains("cute"));

		Keyword tedious = result.negative().stream().filter(k -> k.term().equals("tedious")).findFirst().orElseThrow();
		assertEquals(20, tedious.reviewCount());
		assertEquals(4, tedious.gameCount());
		assertEquals(1.0, tedious.rate());
		assertEquals(0.0, tedious.otherRate());
	}

	@Test
	void 한_게임에서만_나온_키워드와_제외_단어는_빠짐() {
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			long appId = i % 3;
			String text = appId == 0 ? "Stardew farming with quests and fishing minigame" : "Stardew farming with quests";
			reviews.add(new ReviewText(appId, true, text));
			reviews.add(new ReviewText(appId, false, "Boring menus"));
		}
		Set<String> exclude = ReviewKeywordExtractor.words("Stardew Valley");
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), exclude, 10);
		List<String> positive = result.positive().stream().map(Keyword::term).toList();

		assertTrue(positive.contains("quests"));
		assertFalse(positive.contains("fishing minigame")); // 게임 3개 중 1개에서만 나옴
		assertFalse(positive.contains("stardew"));          // 제외 단어
		assertFalse(positive.contains("stardew farming"));  // 제외 단어가 들어간 구절
	}

	@Test
	void 어디에나_나오는_단어는_IDF가_낮음() {
		List<String> corpus = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			corpus.add(i < 10 ? "graphics and crafting" : "graphics only");
		}
		Background bg = Background.of(corpus);
		// 키는 단수형 (graphics → graphic)
		assertTrue(bg.idf("crafting") > bg.idf("graphic"));
		// 구절은 두 단어 중 더 드문 쪽 기준
		assertEquals(bg.idf("crafting"), bg.idf("graphic crafting"));
		// 기준에 없는 단어는 가장 드문 것으로 봄
		assertTrue(bg.idf("unknownword") > bg.idf("crafting"));
	}

	@Test
	void 다른_게임_이름_같은_고유명사는_빠짐() {
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			long appId = i % 3;
			// Stardew Valley는 문장 중간에서 늘 대문자로 시작 → 고유명사, crafting은 소문자
			reviews.add(new ReviewText(appId, true, "Better than Stardew Valley and the crafting is deep."));
			reviews.add(new ReviewText(appId, false, "Too short."));
		}
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10);
		List<String> positive = result.positive().stream().map(Keyword::term).toList();
		assertTrue(positive.contains("crafting"));
		assertFalse(positive.contains("stardew valley"));
		assertFalse(positive.contains("stardew"));
	}

	@Test
	void 제외_단어는_복수형_ies도_맞춤() {
		Set<String> words = ReviewKeywordExtractor.words("Zombies");
		assertTrue(words.contains("zombie")); // 리뷰의 zombie
		assertTrue(words.contains("zomby"));  // 리뷰의 zombies (묶음 키)
	}

	@Test
	void 키워드마다_리뷰_문장_예시() {
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			long appId = i % 4;
			reviews.add(new ReviewText(appId, true, "Nice art. Short."));
			reviews.add(new ReviewText(appId, false,
					"I played it for ten hours. The GRINDING never ends and it ruins everything for me. Ok."));
		}
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10);
		Keyword grinding = result.negative().stream().filter(k -> k.term().equals("grinding")).findFirst().orElseThrow();

		// 최대 3개, 서로 다른 게임에서 먼저
		assertEquals(3, grinding.examples().size());
		assertEquals(3, grinding.examples().stream().map(Example::appId).distinct().count());
		// 키워드가 들어간 문장만, 키워드는 리뷰에 쓰인 그대로 따로
		Example e = grinding.examples().get(0);
		assertEquals("The ", e.before());
		assertEquals("GRINDING", e.match()); // 리뷰에 쓰인 그대로 (전부 대문자는 고유명사로 보지 않음)
		assertEquals(" never ends and it ruins everything for me.", e.after());
	}

	@Test
	void 긴_문장은_키워드_주변만() {
		// crashes 앞뒤를 불용어(and, it)로 두어 두 단어 구절이 생기지 않게
		String longText = "word ".repeat(100) + "and it crashes and " + "again ".repeat(100);
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			reviews.add(new ReviewText(1, false, longText));
			reviews.add(new ReviewText(1, true, "Lovely music here."));
		}
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10);
		Example e = result.negative().stream().filter(k -> k.term().equals("crashes")).findFirst().orElseThrow()
				.examples().get(0);
		assertTrue(e.before().startsWith("..."));
		assertTrue(e.after().endsWith("..."));
		assertTrue((e.before() + e.match() + e.after()).length() <= ReviewKeywordExtractor.EXAMPLE_MAX + 6);
	}

	@Test
	void 분야별로_묶고_리뷰는_한_번만_셈() {
		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			long appId = i % 4;
			reviews.add(new ReviewText(appId, true, "Lovely music."));
			// 앞 10개는 crashes, bugs가 한 리뷰에 같이, 뒤 10개는 refund만
			reviews.add(new ReviewText(appId, false, i < 10 ? "It crashes. So many bugs." : "I want a refund."));
		}
		Map<String, NeedCategory> categories = Map.of("crashes", NeedCategory.BUGS, "bugs", NeedCategory.BUGS,
				"refund", NeedCategory.PRICE);
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10,
				term -> categories.getOrDefault(term, NeedCategory.OTHER));

		List<ReviewKeywordExtractor.CategoryCount> negative = result.negativeCategories();
		assertEquals(NeedCategory.BUGS, negative.get(0).category());
		assertEquals(10, negative.get(0).reviewCount()); // crashes, bugs가 같은 리뷰 10개 → 20이 아니라 10
		assertEquals(0.5, negative.get(0).rate());
		assertTrue(negative.get(0).terms().contains("crashes"));
		assertEquals(NeedCategory.PRICE, negative.get(1).category());
		// 기타(OTHER) 분야는 요약에 없음 (lovely, music)
		assertTrue(result.positiveCategories().isEmpty());
	}

	@Test
	void 리뷰가_없으면_빈_결과() {
		Result result = ReviewKeywordExtractor.extract(List.of(), new Background(0, Map.of()), Set.of(), 10);
		assertTrue(result.positive().isEmpty());
		assertTrue(result.negative().isEmpty());
		assertEquals(0, result.reviewCount());
	}

	private static Background background(List<ReviewText> reviews) {
		return Background.of(reviews.stream().map(ReviewText::content).toList());
	}

	@Test
	void 체크리스트_양식_리뷰는_제외() {
		String checklist = "---{ Graphics }--- ☐ Bad ☑ Good ---{ PC Requirements }--- "
				+ "☑ Potato ☐ Ask NASA if they have a spare computer";
		assertTrue(ReviewKeywordExtractor.isChecklist(checklist));
		assertFalse(ReviewKeywordExtractor.isChecklist("Relaxing farming game."));

		List<ReviewText> reviews = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			long appId = i % 4;
			reviews.add(new ReviewText(appId, true, "Relaxing. Farming with cute animals."));
			reviews.add(new ReviewText(appId, true, checklist));
			reviews.add(new ReviewText(appId, false, "Too much grind. So tedious."));
		}
		Result result = ReviewKeywordExtractor.extract(reviews, background(reviews), Set.of(), 10);
		List<String> positive = result.positive().stream().map(Keyword::term).toList();
		assertEquals(20, result.positiveReviews()); // 체크리스트 20개는 리뷰 수에도 안 셈
		assertFalse(positive.contains("nasa"));
		assertFalse(positive.contains("potato"));
		assertTrue(positive.contains("relaxing"));
		assertEquals(40, Background.of(reviews.stream().map(ReviewText::content).toList()).documents());
	}
}
