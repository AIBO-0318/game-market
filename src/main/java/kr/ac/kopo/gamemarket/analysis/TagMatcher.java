package kr.ac.kopo.gamemarket.analysis;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

import kr.ac.kopo.gamemarket.analysis.GameDataCache.TagInfo;

/**
 * 검색 키워드 → Steam 태그 매칭
 *
 * Steam 태그는 영어라서 한글 키워드는 사전(KOREAN)으로 영어 태그로 바꿔서 찾음
 * 예) "좀비 생존" → Zombies, Survival / "farming sim" → Farming Sim, Farming
 *
 * 쉼표(,)로 여러 소재를 함께 입력 가능: "roguelike, 덱빌딩"
 * 큰따옴표로 감싸면 그 이름의 태그만 정확히 찾음: "\"Building\", \"Co-op Campaign\""
 * 화면에 보이는 한글 태그 이름(TagKorean)으로도 찾음: "블랙 코미디 좀비" → Dark Humor, Zombies
 */
public final class TagMatcher {

	private TagMatcher() {
	}

	// 한글이 들어 있는지 (KOREAN_ALL을 만들 때 쓰므로 먼저 선언)
	private static final Pattern HANGUL = Pattern.compile("[가-힣]");

	// 한글 키워드 → Steam 태그 (키워드가 입력에 포함되어 있으면 매칭)
	private static final Map<String, List<String>> KOREAN = new LinkedHashMap<>();

	static {
		ko("농장", "Farming Sim", "Farming", "Agriculture");
		ko("농사", "Farming Sim", "Farming", "Agriculture");
		ko("좀비", "Zombies");
		ko("생존", "Survival");
		ko("서바이벌", "Survival");
		ko("공포", "Horror", "Survival Horror", "Psychological Horror");
		ko("호러", "Horror", "Survival Horror", "Psychological Horror");
		ko("로그라이크", "Roguelike", "Roguelite", "Action Roguelike");
		ko("로그라이트", "Roguelite", "Roguelike");
		ko("덱빌딩", "Deckbuilding", "Card Battler");
		ko("덱 빌딩", "Deckbuilding", "Card Battler");
		ko("카드", "Card Game", "Card Battler");
		ko("퍼즐", "Puzzle");
		ko("플랫포머", "Platformer");
		ko("메트로배니아", "Metroidvania");
		ko("소울라이크", "Souls-like");
		ko("오픈월드", "Open World");
		ko("오픈필드", "Open World");
		ko("심리 공포", "Psychological Horror");
		ko("알피지", "RPG");
		ko("샌드박스", "Sandbox");
		ko("크래프팅", "Crafting");
		ko("크래프트", "Crafting");
		ko("제작", "Crafting");
		ko("생존 크래프트", "Open World Survival Craft", "Survival", "Crafting");
		ko("서바이벌 크래프트", "Open World Survival Craft", "Survival", "Crafting");
		ko("생존 제작", "Open World Survival Craft", "Survival", "Crafting");
		ko("기지", "Base-Building");
		ko("건설", "Building", "City Builder", "Base-Building");
		ko("도시", "City Builder");
		ko("식민지", "Colony Sim");
		ko("경영", "Management", "Economy");
		ko("시뮬레이션", "Simulation");
		ko("인생", "Life Sim");
		ko("일상", "Life Sim");
		ko("전략", "Strategy");
		ko("실시간 전략", "RTS");
		ko("턴제", "Turn-Based Strategy", "Turn-Based Tactics", "Turn-Based Combat");
		ko("전술", "Tactical");
		ko("디펜스", "Tower Defense");
		ko("슈팅", "Shooter");
		ko("총기", "Shooter");
		ko("탄막", "Bullet Hell", "Shoot 'Em Up");
		ko("레이싱", "Racing");
		ko("자동차", "Racing", "Driving", "Automobile Sim");
		ko("운전", "Driving");
		ko("스포츠", "Sports");
		ko("축구", "Football (Soccer)");
		ko("격투", "Fighting");
		ko("리듬", "Rhythm");
		ko("음악", "Music");
		ko("비주얼노벨", "Visual Novel");
		ko("비주얼 노벨", "Visual Novel");
		ko("연애", "Dating Sim", "Romance");
		ko("미연시", "Dating Sim");
		ko("애니", "Anime");
		ko("귀여운", "Cute");
		ko("픽셀", "Pixel Graphics");
		ko("도트", "Pixel Graphics");
		ko("우주", "Space");
		ko("공상과학", "Sci-fi");
		ko("판타지", "Fantasy");
		ko("다크 판타지", "Dark Fantasy");
		ko("중세", "Medieval");
		ko("해적", "Pirates");
		ko("바다", "Naval", "Underwater");
		ko("탐정", "Detective", "Mystery");
		ko("추리", "Detective", "Mystery");
		ko("미스터리", "Mystery");
		ko("잠입", "Stealth");
		ko("핵앤슬래시", "Hack and Slash");
		ko("롤플레잉", "RPG");
		ko("액션", "Action");
		ko("모험", "Adventure");
		ko("어드벤처", "Adventure");
		ko("협동", "Co-op", "Online Co-Op");
		ko("멀티", "Multiplayer");
		ko("배틀로얄", "Battle Royale");
		ko("캐주얼", "Casual");
		ko("힐링", "Relaxing", "Cozy");
		ko("낚시", "Fishing");
		ko("요리", "Cooking");
		ko("사냥", "Hunting");
		ko("자동화", "Automation");
		ko("공장", "Automation");
		ko("비행", "Flight");
		ko("기차", "Trains");
		ko("탐험", "Exploration");
		ko("스토리", "Story Rich");
		ko("방치", "Idler", "Clicker");
		ko("클리커", "Clicker");
		ko("보드게임", "Board Game");
		ko("던전", "Dungeon Crawler");
		ko("전쟁", "War", "Military");
		ko("군사", "Military");
		ko("2차대전", "World War II");
		ko("아포칼립스", "Post-apocalyptic");
		ko("사이버펑크", "Cyberpunk");
		ko("공룡", "Dinosaurs");
		ko("뱀파이어", "Vampire");
		ko("마법", "Magic");
		ko("로봇", "Robots", "Mechs");
		ko("메카", "Mechs", "Robots");
		ko("메크", "Mechs");
		ko("서부", "Western");
		ko("역사", "Historical");
		ko("코미디", "Comedy", "Funny");
		ko("아케이드", "Arcade");
		ko("레트로", "Retro");
		ko("물리", "Physics");
		ko("교육", "Education");
		ko("파티", "Party Game");
		ko("무역", "Trading", "Economy");
		ko("경제", "Economy");
		ko("정치", "Political");
		ko("닌자", "Ninja");
		ko("크툴루", "Lovecraftian");
		ko("인디", "Indie");
		ko("무료", "Free to Play");

		// 2026-11-16 추가: 게이머가 자주 쓰는 줄임말, 다른 표기 (태그 한글 이름 tag-ko.tsv에 없는 말만)
		ko("시뮬", "Simulation");
		ko("소울류", "Souls-like");
		ko("로그류", "Rogue-like", "Rogue-lite");
		ko("뱀서", "Bullet Heaven");                 // 뱀파이어 서바이버류
		ko("메트로베니아", "Metroidvania");
		ko("쯔꾸르", "RPGMaker");
		ko("알만툴", "RPGMaker");
		ko("익스트랙션", "Extraction Shooter");
		ko("코옵", "Co-op", "Online Co-Op");
		ko("협겜", "Co-op", "Online Co-Op");
		ko("배틀로열", "Battle Royale");
		ko("건축", "Building", "Base-Building");
		ko("집짓기", "Building");
		ko("마을", "City Builder", "Colony Sim");
		ko("타이쿤", "Management", "Economy");
		ko("가게", "Shop Keeper");
		ko("상점", "Shop Keeper");
		ko("수집", "Collectathon", "Creature Collector");
		ko("포켓몬", "Creature Collector");
		ko("아기자기", "Cute", "Cozy");
		ko("잔잔한", "Relaxing");
		ko("어려운", "Difficult");
		ko("고난도", "Difficult");
		ko("하드코어", "Difficult");
		ko("벨트스크롤", "Beat 'em up");
		ko("대전 격투", "Fighting", "2D Fighter", "3D Fighter");
		ko("탑뷰", "Top-Down");
		ko("내러티브", "Narrative");
		ko("텍스트", "Text-Based");
		ko("미소녀", "Anime");
		ko("싱글", "Singleplayer");
		ko("온라인", "Multiplayer");
		ko("택티컬", "Tactical");
		ko("srpg", "Strategy RPG", "Tactical RPG");
		ko("mmo", "MMORPG", "Massively Multiplayer");
	}

	// 한글 사전 + 화면용 한글 태그 이름(TagKorean, 한글이 들어간 2글자 이상) → 영어 태그, 긴 말부터
	// 긴 말이 먼저 맞으면 그 부분은 지워서 짧은 말이 또 걸리지 않게 함
	// ("블랙 코미디"는 Dark Humor만, "코미디"(Comedy, Funny)는 안 걸림 / "도시 건설"은 City Builder만)
	// 같은 말이 양쪽에 있으면 한글 사전 우선 ("로그라이크" → Roguelike, Roguelite, Action Roguelike)
	private static final List<Map.Entry<String, List<String>>> KOREAN_ALL = buildKoreanAll();

	private static List<Map.Entry<String, List<String>>> buildKoreanAll() {
		Map<String, List<String>> all = new LinkedHashMap<>(KOREAN);
		TagKorean.all().forEach((en, ko) -> {
			String key = compact(ko);
			if (key.length() >= 2 && HANGUL.matcher(key).find() && !KOREAN.containsKey(key)) {
				all.computeIfAbsent(key, k -> new ArrayList<>()).add(en);
			}
		});
		List<Map.Entry<String, List<String>>> list = new ArrayList<>(all.entrySet());
		list.sort((a, b) -> b.getKey().length() - a.getKey().length());
		return List.copyOf(list);
	}

	// 키는 띄어쓰기를 없애고 저장 ("오픈 월드", "오픈월드" 모두 매칭되게)
	private static void ko(String keyword, String... tags) {
		KOREAN.put(compact(keyword), List.of(tags));
	}

	private static String compact(String s) {
		return norm(s).replaceAll("\\s+", "");
	}

	// 비교용 이름: 소문자 + 하이픈 제거 (SteamSpy 태그는 "Rogue-like", "Souls-like"처럼 하이픈이 들어 있음)
	private static String norm(String s) {
		return s.toLowerCase().replace("-", "");
	}

	/**
	 * 키워드와 맞는 태그 id 목록
	 */
	public static Set<Long> match(String query, Collection<TagInfo> tags) {
		return collect(query, tags).ids();
	}

	/**
	 * 키워드의 소재 묶음 (같은 말에서 나온 태그끼리 한 묶음, 같은 뜻이라 하나만 맞아도 되는 태그들) - 유사 게임 점수용 (SCH-002)
	 * 예) "농장 경영" → [Farming Sim, Farming, Agriculture], [Management, Economy]
	 *     "roguelike" → [Rogue-like, Action Roguelike, ...] 한 묶음 / "zombie survival" → [Zombies], [Survival]
	 */
	public static List<Set<Long>> groups(String query, Collection<TagInfo> tags) {
		return collect(query, tags).groups();
	}

	// 매칭 결과: 태그 id 전체(찾은 순서) + 소재 묶음
	private record Matched(Set<Long> ids, List<Set<Long>> groups) {
	}

	private static Matched collect(String query, Collection<TagInfo> tags) {
		// 비교용 태그 이름(소문자, 하이픈 제거) → 태그 id
		Map<String, Long> byName = new LinkedHashMap<>();
		for (TagInfo t : tags) {
			byName.putIfAbsent(norm(t.name()), t.id());
		}

		Set<String> wanted = new LinkedHashSet<>();
		Map<String, Set<String>> grouped = new LinkedHashMap<>(); // 묶음 이름 → 태그 이름
		BiConsumer<String, String> add = (group, tag) -> {
			wanted.add(tag);
			grouped.computeIfAbsent(group, k -> new LinkedHashSet<>()).add(tag);
		};

		for (String rawPhrase : phrases(query)) {
			// 따옴표로 감싼 구절은 태그 이름과 정확히 같을 때만 ("\"Building\""이 Deckbuilding에 걸리지 않게)
			// 블루오션 조합 추천(OPP-003, 004)의 "이 조합으로 분석" 링크가 사용
			if (isQuoted(rawPhrase)) {
				String exact = norm(rawPhrase.substring(1, rawPhrase.length() - 1).trim());
				if (byName.containsKey(exact)) {
					add.accept("quoted:" + exact, exact);
				}
				continue;
			}
			String phrase = norm(rawPhrase);

			// 1) 한글 사전, 한글 태그 이름 (띄어쓰기 무시, 긴 말부터 찾고 찾은 부분은 지움), 사전 항목 하나가 한 묶음
			String rest = compact(phrase);
			for (Map.Entry<String, List<String>> e : KOREAN_ALL) {
				if (rest.contains(e.getKey())) {
					e.getValue().forEach(en -> add.accept("ko:" + e.getKey(), norm(en)));
					rest = rest.replace(e.getKey(), "|");
				}
			}

			// 구절 전체가 태그 이름과 똑같으면("farming sim", "open world") 구절에서 나온 태그는 모두 한 소재
			// 아니면("zombie survival") 단어마다 다른 소재
			// (2026-11-18: 더 긴 태그 이름의 일부일 때도 한 소재로 보면 "open world survival"에서 Open World, Survival까지
			//  같은 뜻으로 묶여 둘 중 하나만 있는 게임도 들어왔음 → 똑같을 때만)
			boolean phraseIsTag = byName.containsKey(phrase);

			for (String tag : byName.keySet()) {
				// 2) 구절 전체: 정확히 같음 / 태그에 포함("rogue" → roguelike) / 구절에 단어로 포함("zombie survival game" → survival)
				if (tag.equals(phrase) || (phrase.length() >= 4 && tag.contains(phrase))) {
					add.accept("phrase:" + phrase, tag);
					continue;
				}
				if ((" " + phrase + " ").contains(" " + tag + " ")) {
					add.accept(phraseIsTag ? "phrase:" + phrase : "word:" + tag, tag);
					continue;
				}
				// 3) 단어 단위: 복수형("zombie" → zombies), 앞부분("platform" → platformer)
				//    앞부분 일치는 한 단어 검색일 때만 ("open world"의 world가 World War II에 걸리지 않게)
				String[] words = phrase.split("\\s+");
				for (String word : words) {
					if (word.length() >= 3 && (tag.equals(word) || tag.equals(word + "s") || tag.equals(word + "es")
							|| (words.length == 1 && word.length() >= 5 && tag.startsWith(word)))) {
						add.accept(phraseIsTag ? "phrase:" + phrase : "word:" + word, tag);
						break;
					}
				}
			}
		}

		Set<Long> ids = new LinkedHashSet<>();
		for (String name : wanted) {
			Long id = byName.get(name);
			if (id != null) {
				ids.add(id);
			}
		}
		List<Set<Long>> groups = new ArrayList<>();
		for (Set<String> names : grouped.values()) {
			Set<Long> group = new LinkedHashSet<>();
			for (String name : names) {
				Long id = byName.get(name);
				if (id != null) {
					group.add(id);
				}
			}
			if (!group.isEmpty() && !groups.contains(group)) {
				groups.add(group);
			}
		}
		return new Matched(ids, groups);
	}

	/**
	 * 결과가 없을 때 보여줄 비슷한 키워드 (한글 사전 키워드, 태그 이름 중 글자가 1~2개만 다른 것)
	 * 예) "오픈필드" → 오픈월드, "roguelik" → Roguelike
	 */
	public static List<String> suggest(String query, Collection<TagInfo> tags) {
		List<String> candidates = new ArrayList<>(KOREAN.keySet());
		tags.forEach(t -> candidates.add(t.name()));
		// 화면용 한글 태그 이름도 후보로 ("레벨에디트" → 레벨 에디터), 사전 키워드와 같은 말은 빼고
		TagKorean.all().values().stream().distinct()
				.filter(ko -> HANGUL.matcher(ko).find() && !KOREAN.containsKey(compact(ko)))
				.forEach(candidates::add);

		Map<String, Integer> best = new LinkedHashMap<>();
		for (String phrase : phrases(query)) {
			String p = compact(phrase);
			if (p.length() < 2) {
				continue;
			}
			int maxDist = p.length() <= 4 ? 1 : 2;
			for (String c : candidates) {
				String cc = compact(c);
				if (Math.abs(cc.length() - p.length()) > maxDist) {
					continue;
				}
				int d = editDistance(p, cc);
				if (d > 0 && d <= maxDist) {
					best.merge(c, d, Math::min);
				}
			}
		}
		return best.entrySet().stream()
				.sorted(Map.Entry.comparingByValue())
				.limit(5)
				.map(Map.Entry::getKey)
				.toList();
	}

	// 편집 거리: 한 글자 추가, 삭제, 변경을 몇 번 해야 같아지는지
	static int editDistance(String a, String b) {
		int[] prev = new int[b.length() + 1];
		int[] cur = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) {
			prev[j] = j;
		}
		for (int i = 1; i <= a.length(); i++) {
			cur[0] = i;
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
			}
			int[] tmp = prev;
			prev = cur;
			cur = tmp;
		}
		return prev[b.length()];
	}

	// "Farming Sim" 처럼 큰따옴표로 감싼 구절인지
	static boolean isQuoted(String phrase) {
		return phrase.length() >= 3 && phrase.startsWith("\"") && phrase.endsWith("\"");
	}

	/**
	 * 태그 이름을 정확히 찾도록 큰따옴표로 감쌈 (블루오션 조합 링크용)
	 */
	public static String quote(String tagName) {
		return "\"" + tagName + "\"";
	}

	/**
	 * 쉼표로 나눈 소문자 구절 목록 ("Roguelike, 덱빌딩" → [roguelike, 덱빌딩])
	 */
	public static List<String> phrases(String query) {
		List<String> result = new ArrayList<>();
		for (String p : query.toLowerCase().split("[,/]+")) {
			String s = p.trim().replaceAll("\\s+", " ");
			if (!s.isEmpty()) {
				result.add(s);
			}
		}
		return result;
	}
}
