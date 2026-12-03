package kr.ac.kopo.gamemarket.review;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 리뷰 키워드 추출 (REV-002, TF-IDF)
 *
 * 1. 리뷰를 단어로 나눔: 소문자로, 불용어(the, game, fun ...) 제외, 복수형은 단수로 묶음(bugs → bug)
 * 2. 키워드 후보 = 단어 + 바로 붙어 있는 두 단어 구절(open world, early access)
 * 3. 리뷰 하나에서는 한 번만 셈 (긴 리뷰 하나가 결과를 좌우하지 않게)
 * 4. 점수 = TF x IDF
 *    TF  = 그 그룹(추천 또는 비추천) 리뷰 중 이 키워드가 나온 리뷰의 비율
 *    IDF = ln((기준 리뷰 수 + 1) / (기준 리뷰 중 이 단어가 나온 리뷰 수 + 1)) + 1 → 어디에나 나오는 단어일수록 낮음
 *          기준 리뷰 = 전체 리뷰 표본(Background). 모든 게임의 리뷰와 비교해야 이 소재에서만 유난히 많이 나오는 단어가 드러남
 *          두 단어 구절은 두 단어 중 더 드문 쪽의 IDF를 씀
 * 5. 반대 그룹보다 1.5배 이상 자주 나오는 키워드만 남김
 *    (farm, crop처럼 추천, 비추천 양쪽에 고르게 나오는 소재 단어는 좋거나 싫은 점이 아니므로)
 * 6. 고유명사(다른 게임 이름 Stardew Valley, Animal Crossing 등)는 제외
 *    문장 중간에서 대문자로 시작해 쓰인 비율이 60% 이상이면 고유명사로 봄
 * 7. 키워드마다 그 키워드가 들어간 실제 리뷰 문장 예시 3개 (REV-004)
 *    리뷰는 "도움이 됨" 많은 순으로 받으므로 앞쪽 리뷰부터, 되도록 서로 다른 게임에서 고름
 *
 * 추천 여부는 리뷰를 쓴 사람이 직접 고른 값이라 별도의 감정 분석 없이 긍정, 부정을 나눔
 */
public final class ReviewKeywordExtractor {

	private ReviewKeywordExtractor() {
	}

	static final double MIN_LIFT = 1.5;       // 반대 그룹보다 이 배수 이상 자주 나와야 함
	static final double MIN_RATE = 0.01;      // 그룹 리뷰의 1% 이상에 나와야 함
	static final int MIN_REVIEWS = 3;         // 그리고 최소 리뷰 3개
	/**
	 * 체크리스트 형식 리뷰인지 (☐ Easy ☑ Hard / Ask NASA if they have a spare computer 같은 복사용 양식)
	 * 양식 문구(NASA, potato, paint, grandma ...)가 키워드와 예시로 나와서 키워드 추출과 IDF 표본에서 뺌
	 * (2026-11-16 기준 리뷰 905,000개 중 7,120개, 게임 3,464개)
	 */
	public static boolean isChecklist(String content) {
		return content != null && (content.indexOf('☐') >= 0 || content.indexOf('☑') >= 0
				|| content.indexOf('☒') >= 0); // ☐ ☑ ☒
	}

	static final double PHRASE_COVER = 0.5;   // 단어가 나온 리뷰의 절반 이상이 이 구절이면 단어 대신 구절만 보여줌
	static final int MAX_WORD_LENGTH = 20;    // 이보다 긴 단어는 장난 글(aaaaaaaa...)로 보고 제외
	static final double PROPER_RATIO = 0.6;   // 대문자로 시작해 쓰인 비율이 이 이상이면 고유명사
	static final int EXAMPLES = 3;            // 키워드마다 리뷰 예시 문장 수
	static final int EXAMPLE_MIN = 15;        // 이보다 짧은 문장("Bugs.")은 예시로 안 씀
	static final int EXAMPLE_MAX = 220;       // 이보다 긴 문장은 키워드 주변만 잘라서 보여줌
	static final int REVIEW_REFS = 40;        // 예시를 찾으려고 키워드마다 기억해 둘 리뷰 수

	/**
	 * 추출한 키워드
	 * @param term        화면에 보여줄 표기 (가장 많이 쓰인 형태)
	 * @param score       TF-IDF 점수
	 * @param reviewCount 이 그룹에서 이 키워드가 나온 리뷰 수
	 * @param gameCount   이 그룹에서 이 키워드가 나온 게임 수
	 * @param rate        이 그룹 리뷰 중 나온 비율 (0~1)
	 * @param otherRate   반대 그룹 리뷰 중 나온 비율 (0~1)
	 * @param examples    키워드가 들어간 리뷰 문장 예시 (최대 3개)
	 */
	public record Keyword(String term, double score, int reviewCount, int gameCount, double rate, double otherRate,
			List<Example> examples) {
	}

	/**
	 * 리뷰 문장 예시 (화면에서 키워드를 강조하려고 앞, 키워드, 뒤로 나눔)
	 * @param appId  리뷰가 달린 게임
	 * @param before 키워드 앞 (잘렸으면 ...으로 시작)
	 * @param match  키워드 (리뷰에 쓰인 그대로)
	 * @param after  키워드 뒤 (잘렸으면 ...으로 끝)
	 */
	public record Example(long appId, String before, String match, String after) {
	}

	/**
	 * @param positive        추천 리뷰에서 특히 많이 나온 키워드 (점수 높은 순)
	 * @param negative        비추천 리뷰에서 특히 많이 나온 키워드
	 * @param positiveReviews 분석한 추천 리뷰 수
	 * @param negativeReviews 분석한 비추천 리뷰 수
	 * @param gameCount       리뷰가 있었던 게임 수
	 */
	public record Result(List<Keyword> positive, List<Keyword> negative,
			int positiveReviews, int negativeReviews, int gameCount,
			List<CategoryCount> positiveCategories, List<CategoryCount> negativeCategories) {

		public int reviewCount() {
			return positiveReviews + negativeReviews;
		}
	}

	/**
	 * 분야별 집계 (키워드를 분야로 묶어 한눈에 보이게)
	 * @param category    분야
	 * @param reviewCount 이 그룹에서 이 분야 키워드가 하나라도 나온 리뷰 수 (한 리뷰는 한 번만)
	 * @param rate        이 그룹 리뷰 중 비율 (0~1)
	 * @param terms       이 분야의 대표 키워드 (점수 높은 순, 최대 3개)
	 */
	public record CategoryCount(NeedCategory category, int reviewCount, double rate, List<String> terms) {
	}

	static final int CATEGORY_KEYWORDS = 30; // 분야 집계에 쓰는 키워드 수 (화면 목록보다 넓게)
	static final int CATEGORY_TERMS = 3;

	// 문장, 쉼표, 괄호 등에서 끊음 (끊긴 곳을 넘어 두 단어 구절을 만들지 않게)
	private static final Pattern CLAUSE = Pattern.compile("[.,!?;:()\\[\\]{}\"\\n\\r/|*~=+<>…]+|\\s-+\\s");

	// 문장 나누기 (예시 문장용): 마침표, 느낌표, 물음표 뒤의 공백 또는 줄바꿈
	private static final Pattern SENTENCE = Pattern.compile("(?<=[.!?])\\s+|[\\r\\n]+");

	// 영어 단어 (co-op, pay-to-win 처럼 하이픈, 아포스트로피로 이어진 것도 한 단어)
	private static final Pattern WORD = Pattern.compile("[A-Za-z]+(?:['-][A-Za-z]+)*");

	// 두 글자지만 의미 있는 단어
	private static final Set<String> SHORT_WORDS = Set.of("ai", "ui", "pc", "vr", "hp", "xp", "rpg", "fps");

	// 불용어: 영어 기능어 + 리뷰에 늘 나오지만 무엇이 좋은지, 싫은지 알려주지 않는 단어
	static final Set<String> STOPWORDS = Set.copyOf(List.of( // copyOf: 중복이 있어도 됨
			// 기능어
			"the", "and", "for", "but", "not", "you", "your", "yours", "are", "was", "were", "been", "being", "have",
			"has", "had", "having", "this", "that", "these", "those", "there", "here", "with", "without", "from",
			"into", "onto", "about", "above", "below", "over", "under", "again", "then", "than", "once", "when",
			"where", "why", "how", "what", "which", "who", "whom", "whose", "all", "any", "both", "each", "few",
			"more", "most", "other", "some", "such", "only", "own", "same", "too", "very", "can", "will", "just",
			"should", "would", "could", "might", "must", "shall", "may", "now", "our", "ours", "they", "them",
			"their", "theirs", "him", "his", "her", "hers", "she", "its", "itself", "myself", "yourself",
			"themselves", "himself", "herself", "ourselves", "who", "did", "does", "doing", "done", "because",
			"until", "while", "between", "through", "during", "before", "after", "off", "out", "upon", "also",
			"yet", "nor", "per", "via", "etc", "lol", "lmao", "omg", "tho", "though", "although", "however",
			"even", "still", "ever", "never", "always", "often", "sometimes", "really", "quite", "pretty",
			"much", "many", "lot", "lots", "bit", "little", "way", "thing", "something", "anything", "everything",
			"nothing", "someone", "anyone", "everyone", "nobody", "somebody", "everybody", "else", "yes", "yeah",
			"get", "gets", "got", "getting", "gotten", "make", "makes", "made", "making", "take", "takes", "took",
			"give", "gives", "gave", "put", "use", "used", "using", "let", "lets", "say", "says", "said", "go",
			"goes", "went", "gone", "going", "come", "comes", "came", "coming", "know", "knew", "known", "think",
			"thought", "see", "saw", "seen", "look", "looks", "looked", "want", "wanted", "need", "needs", "needed",
			"try", "tried", "trying", "keep", "kept", "seem", "seems", "seemed", "feel", "feels", "felt", "find",
			"found", "start", "started", "end", "ended", "back", "first", "last", "next", "one", "two", "three",
			"new", "old", "whole", "every", "another", "enough", "almost", "already", "actually", "basically",
			"literally", "probably", "maybe", "perhaps", "definitely", "absolutely", "totally", "completely",
			"simply", "especially", "honestly", "seriously", "overall", "anyway", "far", "well", "able", "sure",
			"like", "liked", "likes", "unless", "since", "able", "inside", "around", "along", "within",
			"instead", "rather", "less", "least", "right", "left", "long", "away", "day", "days", "year", "years",
			"hour", "hours", "minute", "minutes", "time", "times", "point", "part", "kind", "sort", "type",
			// 리뷰에서 늘 쓰이지만 소재, 니즈를 알려주지 않는 단어
			"game", "games", "gaming", "gameplay", "play", "plays", "played", "playing", "steam", "review",
			"reviews", "recommend", "recommended", "recommendation", "buy", "bought", "buying", "purchase",
			"purchased", "good", "great", "nice", "best", "better", "bad", "worse", "worst", "fun", "love", "loved",
			"loving", "hate", "hated", "enjoy", "enjoyed", "enjoying", "enjoyable", "amazing", "awesome", "cool",
			"fantastic", "excellent", "perfect", "terrible", "horrible", "awful", "boring", "fine", "okay", "ok",
			"decent", "solid", "worth", "people", "person", "guy", "guys", "dev", "devs", "developer",
			"developers", "experience", "fan", "fans", "title", "genre", "version", "rating", "positive",
			"negative", "thumb", "thumbs", "update", "edit", "edited", "cannot", "reason", "half", "due", "entire",
			"looking", "pros", "cons", "con", "stuff", "bunch", "lot", "plenty", "tons", "ton", "certain", "aspect",
			"aspects", "overall", "sense", "whatever", "anymore", "otherwise", "unfortunately", "especially",
			"different", "specific", "help", "big", "either", "ago", "against", "quickly", "extremely",
			"overwhelmingly", "check", "forget", "thank", "thanks", "life", "live", "real", "reality",
			// 어떤 소재에서나 나오는 불만 표현 (무엇이 불만인지는 알려주지 않음)
			"issue", "issues", "problem", "problems", "fix", "fixed", "fixing", "lack", "lacking", "potential",
			"idea", "concept", "change", "changed",
			"matter", "given", "opinion", "happen", "happened", "hope", "added", "current", "longer", "fact",
			"heard", "watch", "job", "care", "add", "personally", "example", "examples",
			// 아포스트로피 없이 쓴 축약형
			"dont", "doesnt", "didnt", "cant", "wont", "isnt", "arent", "wasnt", "werent", "im", "ive", "youre",
			"thats", "theres", "wouldnt", "couldnt", "shouldnt", "havent", "hasnt",
			// 예시 문장을 보면 니즈와 상관없는 뜻으로 주로 쓰인 단어 (every single, states that, loads of)
			"single", "state", "states", "load", "loads",
			// 여러 소재 분석 결과에서 자주 보였지만 의미 없는 단어 (2026-11-10 태그 220개로 확인)
			"means", "mean", "down", "actual", "become", "becomes", "behind", "supposed", "act", "second", "tell",
			"guess", "despite", "mostly", "highly", "truly", "past", "several", "rest", "none", "set", "order",
			"except", "later", "multiple", "necessary", "please", "possible", "today", "currently", "entirely",
			"incredibly", "heavily", "saying", "call", "offer", "allow", "allows", "outside", "place", "close",
			"clear", "hand", "word", "number", "numbers", "amount", "top", "full", "super", "show", "require",
			"requires", "based", "name", "read", "side", "deal", "major", "minor", "moment", "moments", "mind",
			"stop", "move", "pick", "ask", "talk", "talking", "remember", "wait", "week", "weeks", "months",
			"spend", "spent", "main", "similar", "special", "useful", "expected", "attempt",
			"attention", "breaking", "break", "lines", "line", "anymore",
			"decided", "waiting", "high", "wish", "case", "couple", "cause", "forward", "stand", "giving", "told",
			"available", "clearly", "continue", "easily", "exact", "figure", "final", "finally", "fully", "obvious",
			"properly", "soon", "starting", "stay", "step", "taking", "true", "interested", "hoping", "result",
			"sit", "man", "front", "process", "position", "thinking", "common", "factor",
			// 2026-11-23 사전 점검 때 니즈 목록에 끼어들던 뜻 없는 말 (한글로 옮겨도 플레이어 니즈가 아님)
			"miss", "bring", "met", "expect", "focus", "among", "throughout", "ultimately", "compared", "built",
			"kinda", "alot", "general", "increase", "exist", "hear", "forth", "follow", "men", "send", "important",
			"return", "existing", "mon", "mildly", "correct", "decide", "que", "jogo", "dozen", "nowhere",
			"joking", "aside", "maximum", "trouble", "concern", "responses", "wanting", "respond", "com", "www",
			"https", "constant", "rip", "third", "ass", "recent", "called", "genuinely", "included", "official",
			"red", "removing", "copy", "spot", "extra", "absolute", "sold", "greatest", "biggest"));

	/**
	 * IDF 기준이 되는 리뷰 통계 (전체 리뷰 표본에서 단어별로 나온 리뷰 수)
	 * @param documents 기준 리뷰 수
	 * @param df        단어 → 나온 리뷰 수 (드문 단어는 제외해 둠, 없으면 0으로 봄)
	 */
	public record Background(int documents, Map<String, Integer> df) {

		static final int MIN_DF = 3; // 이보다 적게 나온 단어는 저장하지 않음 (메모리 절약)

		/**
		 * 리뷰 본문들로 통계 생성 (본문을 하나씩 받아 처리하므로 전체를 메모리에 올리지 않아도 됨)
		 */
		public static Background of(Iterable<String> contents) {
			Map<String, Integer> df = new HashMap<>();
			int documents = 0;
			for (String content : contents) {
				if (isChecklist(content)) {
					continue;
				}
				documents++;
				for (String w : words(content)) {
					df.merge(w, 1, Integer::sum);
				}
			}
			df.values().removeIf(v -> v < MIN_DF);
			return new Background(documents, Map.copyOf(df));
		}

		double idf(String key) {
			double max = 0;
			for (String w : key.split(" ")) {
				max = Math.max(max, Math.log((documents + 1.0) / (df.getOrDefault(w, 0) + 1.0)) + 1);
			}
			return max;
		}
	}

	/**
	 * 리뷰 한 개의 키워드 후보 (단어 + 두 단어 구절)
	 * @return 묶음 키(소문자, 단수) → 실제 표기, 같은 키는 한 번만
	 *         표기는 소문자. 단, 문장 중간에서 대문자로 시작한 단어(Stardew)는 그대로 두어 고유명사 판단에 씀
	 */
	static Map<String, String> terms(String text) {
		Map<String, String> result = new LinkedHashMap<>();
		if (text == null || text.isBlank()) {
			return result;
		}
		for (String clause : CLAUSE.split(text.replace('’', '\''))) {
			String prevKey = null;
			String prevWord = null;
			boolean first = true; // 절의 첫 단어는 원래 대문자로 쓰므로 고유명사 판단에서 뺌
			Matcher m = WORD.matcher(clause);
			while (m.find()) {
				String original = m.group();
				if (original.endsWith("'s") || original.endsWith("'S")) {
					original = original.substring(0, original.length() - 2); // game's → game
				}
				String lowerWord = original.toLowerCase(Locale.ROOT);
				String word = !first && isTitleCase(original) ? original : lowerWord;
				first = false;
				String key = isContentWord(lowerWord) ? normalize(lowerWord) : null;
				// 원래 단어와 단수형 둘 다 확인 (always → alway 처럼 잘못 줄어든 경우 대비)
				if (key == null || STOPWORDS.contains(lowerWord) || STOPWORDS.contains(key)) {
					prevKey = null; // 불용어가 끼면 구절을 끊음 (story is great → story)
					continue;
				}
				result.putIfAbsent(key, word);
				if (prevKey != null && !prevKey.equals(key)) {
					result.putIfAbsent(prevKey + " " + key, prevWord + " " + word);
				}
				prevKey = key;
				prevWord = word;
			}
		}
		return result;
	}

	// 첫 글자만 대문자 (Stardew). NPC, HUGE 같은 전부 대문자는 아님
	private static boolean isTitleCase(String word) {
		return word.length() > 1 && Character.isUpperCase(word.charAt(0))
				&& word.substring(1).equals(word.substring(1).toLowerCase(Locale.ROOT));
	}

	/**
	 * 게임 이름 등에서 제외할 단어 목록을 만들 때 사용 (terms와 같은 기준으로 묶은 단어)
	 * zombies는 묶음 키가 zomby라서 리뷰의 zombie와 맞도록 s만 뗀 형태도 함께 넣음
	 */
	public static Set<String> words(String text) {
		Set<String> result = new HashSet<>();
		for (var e : terms(text).entrySet()) {
			if (!e.getKey().contains(" ")) {
				result.add(e.getKey());
				String lower = e.getValue().toLowerCase(Locale.ROOT);
				if (lower.endsWith("ies")) {
					result.add(lower.substring(0, lower.length() - 1));
				}
			}
		}
		return result;
	}

	private static boolean isContentWord(String word) {
		if (word.indexOf('\'') >= 0 || word.length() > MAX_WORD_LENGTH) {
			return false; // don't, i'm 같은 축약형, 장난 글
		}
		return word.length() >= 3 || SHORT_WORDS.contains(word);
	}

	/**
	 * 화면 표기(open worlds)를 묶음 키(open world)로 (키워드 사전 찾기용)
	 */
	public static String keyOf(String term) {
		List<String> keys = new ArrayList<>();
		for (String w : term.strip().toLowerCase(Locale.ROOT).split("\\s+")) {
			keys.add(normalize(w));
		}
		return String.join(" ", keys);
	}

	/**
	 * 복수형을 단수로 묶음 (enemies → enemy, bugs → bug, classes → class, crashes → crash)
	 * 묶음 키로만 쓰고 화면에는 실제로 가장 많이 쓰인 표기를 보여주므로 완벽하지 않아도 됨
	 */
	static String normalize(String word) {
		int n = word.length();
		if (n > 4 && word.endsWith("ies")) {
			return word.substring(0, n - 3) + "y";
		}
		// -sses, -ches, -shes, -xes 는 es까지 뗌 (classes → class, matches → match)
		if (n > 4 && (word.endsWith("sses") || word.endsWith("ches") || word.endsWith("shes") || word.endsWith("xes"))) {
			return word.substring(0, n - 2);
		}
		if (n > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") && !word.endsWith("is")) {
			return word.substring(0, n - 1);
		}
		return word;
	}

	/**
	 * 리뷰 묶음에서 추천, 비추천 키워드 추출
	 * @param background   IDF 기준 (전체 리뷰 표본)
	 * @param excludeWords 제외할 단어 (words()로 만든 것, 예: 게임 이름) - 이 단어가 들어간 구절도 제외
	 * @param limit        그룹마다 키워드 수
	 */
	public static Result extract(Collection<ReviewText> reviews, Background background, Set<String> excludeWords,
			int limit) {
		return extract(reviews, background, excludeWords, limit, null);
	}

	/**
	 * @param categoryOf 키워드 표기 → 분야 (null이면 분야 집계 안 함)
	 */
	public static Result extract(Collection<ReviewText> reviews, Background background, Set<String> excludeWords,
			int limit, Function<String, NeedCategory> categoryOf) {
		Map<String, Stat> stats = new HashMap<>();
		Set<Long> games = new HashSet<>();
		int positiveReviews = 0;
		int negativeReviews = 0;

		for (ReviewText r : reviews) {
			if (isChecklist(r.content())) {
				continue; // 체크리스트 양식 리뷰는 분석하지 않음 (리뷰 수에도 안 셈)
			}
			Map<String, String> terms = terms(r.content());
			if (terms.isEmpty()) {
				continue;
			}
			games.add(r.appId());
			// 그룹 안에서 몇 번째 리뷰인지 (분야별로 리뷰를 한 번만 세려고)
			int index = r.votedUp() ? positiveReviews++ : negativeReviews++;
			for (var e : terms.entrySet()) {
				if (!excluded(e.getKey(), excludeWords)) {
					stats.computeIfAbsent(e.getKey(), k -> new Stat()).add(r, e.getValue(), index);
				}
			}
		}

		// 게임이 여러 개면 한 게임에서만 나온 키워드(고유명사, 그 게임만의 문제)는 제외
		int minGames = games.size() >= 3 ? 2 : 1;
		int top = Math.max(limit, categoryOf == null ? 0 : CATEGORY_KEYWORDS);
		List<Candidate> positive = rank(stats, background, true, positiveReviews, negativeReviews, minGames, top);
		List<Candidate> negative = rank(stats, background, false, negativeReviews, positiveReviews, minGames, top);
		return new Result(keywords(positive, true, limit), keywords(negative, false, limit),
				positiveReviews, negativeReviews, games.size(),
				categories(positive, true, positiveReviews, categoryOf),
				categories(negative, false, negativeReviews, categoryOf));
	}

	// 화면 목록에 보여줄 키워드 (이것만 예시 문장을 찾음)
	private static List<Keyword> keywords(List<Candidate> candidates, boolean up, int limit) {
		return candidates.stream()
				.limit(limit)
				.map(c -> new Keyword(c.stat().surface(), c.score(), c.count(), c.games(), c.rate(), c.otherRate(),
						examples(c.stat(), up)))
				.toList();
	}

	/**
	 * 분야별 집계: 상위 키워드를 분야로 묶고, 그 분야 키워드가 하나라도 나온 리뷰 수로 순위
	 * (같은 리뷰에 crash, bug가 같이 있어도 버그 분야는 1번만 셈. 기타 분야는 뺌)
	 */
	private static List<CategoryCount> categories(List<Candidate> candidates, boolean up, int n,
			Function<String, NeedCategory> categoryOf) {
		if (categoryOf == null || n == 0) {
			return List.of();
		}
		Map<NeedCategory, BitSet> reviewsBy = new LinkedHashMap<>();
		Map<NeedCategory, List<String>> termsBy = new LinkedHashMap<>();
		for (Candidate c : candidates) { // 점수 높은 순
			String term = c.stat().surface();
			NeedCategory category = categoryOf.apply(term);
			if (category == null || category == NeedCategory.OTHER) {
				continue;
			}
			reviewsBy.computeIfAbsent(category, k -> new BitSet()).or(c.stat().reviewIndexes(up));
			List<String> terms = termsBy.computeIfAbsent(category, k -> new ArrayList<>());
			if (terms.size() < CATEGORY_TERMS) {
				terms.add(term);
			}
		}
		return reviewsBy.entrySet().stream()
				.map(e -> {
					int count = e.getValue().cardinality();
					return new CategoryCount(e.getKey(), count, (double) count / n, List.copyOf(termsBy.get(e.getKey())));
				})
				.sorted(Comparator.comparingInt(CategoryCount::reviewCount).reversed())
				.toList();
	}

	private static boolean excluded(String key, Set<String> excludeWords) {
		if (excludeWords == null || excludeWords.isEmpty()) {
			return false;
		}
		for (String w : key.split(" ")) {
			if (excludeWords.contains(w)) {
				return true;
			}
		}
		return false;
	}

	private record Candidate(String key, Stat stat, double score, int count, int games, double rate,
			double otherRate) {
	}

	// 조건을 통과한 키워드 후보 (점수 높은 순, 최대 limit개)
	private static List<Candidate> rank(Map<String, Stat> stats, Background background, boolean up, int n, int otherN,
			int minGames, int limit) {
		if (n == 0) {
			return List.of();
		}
		int minReviews = Math.max(MIN_REVIEWS, (int) Math.ceil(n * MIN_RATE));

		List<Candidate> candidates = new ArrayList<>();
		for (var e : stats.entrySet()) {
			Stat s = e.getValue();
			int count = s.count(up);
			if (count < minReviews || s.games(up).size() < minGames) {
				continue;
			}
			double rate = (double) count / n;
			double otherRate = otherN == 0 ? 0 : (double) s.count(!up) / otherN;
			if (rate < MIN_LIFT * otherRate || s.properRatio() >= PROPER_RATIO) {
				continue;
			}
			double idf = background.idf(e.getKey());
			candidates.add(new Candidate(e.getKey(), s, rate * idf, count, s.games(up).size(), rate, otherRate));
		}

		// 대부분 구절로 쓰인 단어는 구절만 남김 (early, access → early access)
		Set<String> covered = new HashSet<>();
		for (Candidate c : candidates) {
			if (!c.key().contains(" ")) {
				continue;
			}
			for (String w : c.key().split(" ")) {
				Stat ws = stats.get(w);
				if (ws != null && c.stat().count(up) >= PHRASE_COVER * ws.count(up)) {
					covered.add(w);
				}
			}
		}

		return candidates.stream()
				.filter(c -> !covered.contains(c.key()))
				.sorted(Comparator.comparingDouble(Candidate::score).reversed().thenComparing(Candidate::key))
				.limit(limit)
				.toList();
	}

	/**
	 * 키워드가 들어간 리뷰 문장 예시
	 * 먼저 서로 다른 게임에서 찾고, 모자라면 같은 게임의 다른 리뷰에서 채움
	 */
	static List<Example> examples(Stat s, boolean up) {
		Pattern pattern = s.pattern();
		List<ReviewText> reviews = s.reviews(up);
		boolean[] used = new boolean[reviews.size()];
		Set<Long> games = new HashSet<>();
		List<Example> result = new ArrayList<>();
		for (int pass = 0; pass < 2 && result.size() < EXAMPLES; pass++) {
			for (int i = 0; i < reviews.size() && result.size() < EXAMPLES; i++) {
				ReviewText r = reviews.get(i);
				if (used[i] || (pass == 0 && games.contains(r.appId()))) {
					continue;
				}
				Example e = findSentence(r, pattern);
				if (e != null) {
					result.add(e);
					used[i] = true;
					games.add(r.appId());
				}
			}
		}
		return result;
	}

	/**
	 * 리뷰에서 키워드가 들어간 첫 문장 (너무 짧으면 건너뜀, 너무 길면 키워드 주변만)
	 */
	static Example findSentence(ReviewText r, Pattern pattern) {
		if (r.content() == null) {
			return null;
		}
		for (String raw : SENTENCE.split(r.content())) {
			String t = raw.strip();
			Matcher m = pattern.matcher(t);
			if (t.length() < EXAMPLE_MIN || !m.find()) {
				continue;
			}
			int start = 0;
			int end = t.length();
			if (end > EXAMPLE_MAX) {
				start = Math.max(0, m.start() - EXAMPLE_MAX / 2);
				end = Math.min(t.length(), start + EXAMPLE_MAX);
				start = Math.max(0, end - EXAMPLE_MAX);
				// 단어 중간에서 자르지 않게 공백 위치로 맞춤
				int space = t.indexOf(' ', start);
				if (start > 0 && space >= 0 && space < m.start()) {
					start = space + 1;
				}
				space = t.lastIndexOf(' ', end);
				if (end < t.length() && space > m.end()) {
					end = space;
				}
			}
			String before = (start > 0 ? "..." : "") + t.substring(start, m.start());
			String after = t.substring(m.end(), end) + (end < t.length() ? "..." : "");
			return new Example(r.appId(), before, t.substring(m.start(), m.end()), after);
		}
		return null;
	}

	// 키워드 하나의 그룹별 등장 리뷰 수, 게임, 표기
	private static class Stat {
		int positive;
		int negative;
		final Set<Long> positiveGames = new HashSet<>();
		final Set<Long> negativeGames = new HashSet<>();
		final Map<String, Integer> surfaces = new HashMap<>();
		// 예시 문장을 찾을 리뷰 (앞쪽 REVIEW_REFS개만)
		final List<ReviewText> positiveReviews = new ArrayList<>();
		final List<ReviewText> negativeReviews = new ArrayList<>();
		// 이 키워드가 나온 리뷰 번호 (그룹 안 번호, 분야별 집계용)
		final BitSet positiveIndexes = new BitSet();
		final BitSet negativeIndexes = new BitSet();

		void add(ReviewText r, String surface, int index) {
			if (r.votedUp()) {
				positive++;
				positiveGames.add(r.appId());
				positiveIndexes.set(index);
			} else {
				negative++;
				negativeGames.add(r.appId());
				negativeIndexes.set(index);
			}
			List<ReviewText> refs = reviews(r.votedUp());
			if (refs.size() < REVIEW_REFS) {
				refs.add(r);
			}
			surfaces.merge(surface, 1, Integer::sum);
		}

		List<ReviewText> reviews(boolean up) {
			return up ? positiveReviews : negativeReviews;
		}

		BitSet reviewIndexes(boolean up) {
			return up ? positiveIndexes : negativeIndexes;
		}

		// 리뷰에 쓰인 표기들로 찾는 정규식 (대소문자 무시, 단어 단위, 구절은 사이 공백 여러 개 허용)
		Pattern pattern() {
			List<String> forms = surfaces.keySet().stream()
					.map(f -> f.toLowerCase(Locale.ROOT)).distinct()
					.sorted(Comparator.comparingInt(String::length).reversed())
					.map(f -> String.join("\\s+", Arrays.stream(f.split(" ")).map(Pattern::quote).toList()))
					.toList();
			return Pattern.compile("(?<![A-Za-z])(?:" + String.join("|", forms) + ")(?![A-Za-z])", Pattern.CASE_INSENSITIVE);
		}

		int count(boolean up) {
			return up ? positive : negative;
		}

		Set<Long> games(boolean up) {
			return up ? positiveGames : negativeGames;
		}

		// 가장 많이 쓰인 표기 (소문자로, 같으면 짧은 것)
		String surface() {
			Map<String, Integer> lower = new HashMap<>();
			surfaces.forEach((k, v) -> lower.merge(k.toLowerCase(Locale.ROOT), v, Integer::sum));
			return lower.entrySet().stream()
					.max(Map.Entry.<String, Integer>comparingByValue()
							.thenComparing(e -> -e.getKey().length()))
					.map(Map.Entry::getKey).orElse("");
		}

		// 대문자로 시작해 쓰인 비율 (0~1)
		double properRatio() {
			int total = 0;
			int title = 0;
			for (var e : surfaces.entrySet()) {
				total += e.getValue();
				if (Character.isUpperCase(e.getKey().charAt(0))) {
					title += e.getValue();
				}
			}
			return total == 0 ? 0 : (double) title / total;
		}
	}
}
