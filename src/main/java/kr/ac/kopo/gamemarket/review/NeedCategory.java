package kr.ac.kopo.gamemarket.review;

/**
 * 플레이어 니즈 분야 (키워드를 묶어 한눈에 보이게, REV-003)
 * 키워드마다 분야는 resources/review/keywords-ko.tsv 의 3번째 열
 */
public enum NeedCategory {

	GAMEPLAY("게임 요소"),
	CONTENT("콘텐츠 양, 반복"),
	DIFFICULTY("난이도, 밸런스"),
	CONTROLS("조작, UI"),
	GRAPHICS("그래픽, 사운드"),
	STORY("스토리, 분위기"),
	MULTI("멀티플레이, 커뮤니티"),
	BUGS("버그, 최적화"),
	PRICE("가격, 과금"),
	DEV("개발, 운영"),
	OTHER("기타"); // 분야 요약에서는 빼고 키워드 목록에만 보임

	private final String label;

	NeedCategory(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	/**
	 * 사전의 분야 이름 → 분야 (없거나 모르는 이름이면 GAMEPLAY)
	 */
	public static NeedCategory of(String code) {
		if (code == null || code.isBlank()) {
			return GAMEPLAY;
		}
		try {
			return valueOf(code.strip());
		} catch (IllegalArgumentException e) {
			return GAMEPLAY;
		}
	}
}
