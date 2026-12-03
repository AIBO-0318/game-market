package kr.ac.kopo.gamemarket.analysis;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import kr.ac.kopo.gamemarket.analysis.GameDataCache.TagInfo;

/**
 * 검색어 → 게임 이름 매칭 (레퍼런스 게임 분석)
 *
 * 검색어가 게임 이름과 같으면 그 게임과 비슷한 게임들의 시장을 분석함
 * 예) "Stardew Valley", "stardewvalley" → Stardew Valley
 *
 * Steam은 한글 게임 이름을 주지 않아서 한글 이름, 줄임말은 사전(ALIAS)으로 영어 이름으로 바꿈
 * 예) "메이플스토리" → MapleStory, "배그" → PUBG: BATTLEGROUNDS
 */
public final class GameMatcher {

	private GameMatcher() {
	}

	// 한글 이름, 줄임말 → 영어 게임 이름 (모두 key()로 바꿔서 저장)
	private static final Map<String, String> ALIAS = new HashMap<>();

	static {
		alias("MapleStory", "메이플스토리", "메이플");
		alias("PUBG: BATTLEGROUNDS", "배틀그라운드", "배그", "pubg");
		alias("Counter-Strike 2", "카운터스트라이크2", "카운터스트라이크", "카스2", "카스", "cs2", "csgo");
		alias("Apex Legends", "에이펙스레전드", "에이펙스", "apex");
		alias("Grand Theft Auto V", "gta5", "gtav", "지티에이5", "그랜드테프트오토5");
		alias("Black Myth: Wukong", "검은신화오공", "검은신화", "오공");
		alias("Team Fortress 2", "팀포트리스2", "팀포2", "tf2");
		alias("Left 4 Dead 2", "레프트4데드2", "레포데2", "레포데", "l4d2");
		alias("Unturned", "언턴드");
		alias("Palworld", "팰월드");
		alias("New World: Aeternum", "뉴월드");
		alias("Lost Ark", "로스트아크", "로아");
		alias("Terraria", "테라리아");
		alias("Tom Clancy's Rainbow Six Siege", "레인보우식스시즈", "레인보우식스", "레식", "r6");
		alias("Garry's Mod", "게리모드");
		alias("Rust", "러스트");
		alias("ELDEN RING", "엘든링");
		alias("Stardew Valley", "스타듀밸리", "스타듀");
		alias("The Witcher 3: Wild Hunt", "위쳐3", "위처3");
		alias("HELLDIVERS 2", "헬다이버즈2", "헬다이버즈");
		alias("Baldur's Gate 3", "발더스게이트3", "발더스게이트", "발게3");
		alias("Cyberpunk 2077", "사이버펑크2077", "사이버펑크");
		alias("Among Us", "어몽어스");
		alias("Dead by Daylight", "데드바이데이라이트", "데바데", "dbd");
		alias("ARK: Survival Evolved", "아크서바이벌이볼브드", "아크");
		alias("The Forest", "더포레스트");
		alias("PAYDAY 2", "페이데이2");
		alias("Warframe", "워프레임");
		alias("Destiny 2", "데스티니2", "데스티니");
		alias("War Thunder", "워썬더");
		alias("Fall Guys", "폴가이즈");
		alias("Hogwarts Legacy", "호그와트레거시");
		alias("Path of Exile", "패스오브엑자일", "poe");
		alias("Path of Exile 2", "패스오브엑자일2", "poe2");
		alias("Monster Hunter Wilds", "몬스터헌터와일즈", "몬헌와일즈");
		alias("Monster Hunter: World", "몬스터헌터월드", "몬헌월드");
		alias("Euro Truck Simulator 2", "유로트럭시뮬레이터2", "유로트럭2", "유로트럭");
		alias("Phasmophobia", "파스모포비아");
		alias("Red Dead Redemption 2", "레드데드리뎀션2", "레데리2", "rdr2");
		alias("Rocket League", "로켓리그");
		alias("Don't Starve Together", "돈스타브투게더", "돈스타브");
		alias("Lethal Company", "리썰컴퍼니");
		alias("Valheim", "발헤임");
		alias("Dying Light", "다잉라이트");
		alias("Project Zomboid", "프로젝트좀보이드", "좀보이드");
		alias("DayZ", "데이즈");
		alias("7 Days to Die", "세븐데이즈투다이", "7데이즈투다이");
		alias("Fallout 4", "폴아웃4");
		alias("Raft", "래프트");
		alias("Sekiro: Shadows Die Twice", "세키로");
		alias("Sid Meier's Civilization VI", "문명6", "시드마이어의문명6");
		alias("Cities: Skylines", "시티즈스카이라인");
		alias("Mount & Blade II: Bannerlord", "마운트앤블레이드2", "배너로드");
		alias("NARAKA: BLADEPOINT", "나라카");
		alias("Satisfactory", "새티스팩토리");
		alias("Sons Of The Forest", "선즈오브더포레스트");
		alias("Human Fall Flat", "휴먼폴플랫");
		alias("Portal 2", "포탈2");
		alias("The Sims 4", "심즈4", "심즈");
		alias("Hollow Knight", "할로우나이트");
		alias("DARK SOULS III", "다크소울3");
		alias("The Binding of Isaac: Rebirth", "아이작의번제", "아이작");
		alias("Deep Rock Galactic", "딥락갤럭틱");
		alias("Sea of Thieves", "씨오브시브즈");
		alias("The Elder Scrolls V: Skyrim Special Edition", "스카이림");
		alias("Hearts of Iron IV", "하츠오브아이언4", "하츠오브아이언");
		alias("Subnautica", "서브노티카");
		alias("No Man's Sky", "노맨즈스카이");
		alias("Risk of Rain 2", "리스크오브레인2");
		alias("Hades", "하데스");
		alias("Undertale", "언더테일");
		alias("Vampire Survivors", "뱀파이어서바이버즈", "뱀서");
		alias("Factorio", "팩토리오");
		alias("RimWorld", "림월드");
		alias("It Takes Two", "잇테이크투");
		alias("Slay the Spire", "슬레이더스파이어", "슬더스");
		alias("Cuphead", "컵헤드");
		alias("Dead Cells", "데드셀");
		alias("DAVE THE DIVER", "데이브더다이버", "데이브");
		alias("Black Desert", "검은사막");
		alias("Eternal Return", "이터널리턴");
		alias("Balatro", "발라트로");
	}

	private static void alias(String english, String... names) {
		for (String n : names) {
			ALIAS.put(key(n), key(english));
		}
	}

	/**
	 * 비교용 이름: 소문자, 글자와 숫자만 (띄어쓰기, 기호, ™ ® 제거)
	 * "PUBG: BATTLEGROUNDS" → pubgbattlegrounds
	 */
	public static String key(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
	}

	/**
	 * 검색어와 이름이 같은 게임 (없으면 null)
	 * - 쉼표로 여러 소재를 넣으면 키워드 검색
	 * - 검색어가 태그 이름과 똑같으면 키워드 검색 우선 (사전에 있는 이름은 예외)
	 * - 같은 이름이 여러 개면 보유자 많은 게임
	 */
	public static GameInfo find(String query, Collection<GameInfo> games, Collection<TagInfo> tags) {
		if (query.contains(",") || query.contains("/")) {
			return null;
		}
		String k = key(query);
		if (k.length() < 2) {
			return null;
		}
		String alias = ALIAS.get(k);
		if (alias == null && tags.stream().anyMatch(t -> key(t.name()).equals(k))) {
			return null;
		}
		String target = alias != null ? alias : k;

		GameInfo exact = best(games.stream().filter(g -> key(g.name()).equals(target)).toList());
		if (exact != null || alias == null) {
			return exact;
		}
		// 사전 이름은 뒤에 붙은 부제까지 허용 ("Grand Theft Auto V" → Grand Theft Auto V Legacy)
		return best(games.stream().filter(g -> key(g.name()).startsWith(target)).toList());
	}

	/**
	 * 이름에 검색어가 들어간 게임 (보유자 많은 순) - 키워드 검색 화면에서 "게임 이름으로 분석하기" 후보
	 * 예) "stardew" → Stardew Valley
	 */
	public static List<GameInfo> candidates(String query, Collection<GameInfo> games, int limit) {
		String k = key(query);
		String target = ALIAS.getOrDefault(k, k);
		if (target.length() < 4 || query.contains(",")) {
			return List.of();
		}
		return games.stream()
				.filter(g -> key(g.name()).contains(target))
				.sorted(Comparator.comparingLong(GameInfo::ownersMid).reversed())
				.limit(limit)
				.toList();
	}

	private static GameInfo best(List<GameInfo> list) {
		return list.stream().max(Comparator.comparingLong(GameInfo::ownersMid)).orElse(null);
	}
}
