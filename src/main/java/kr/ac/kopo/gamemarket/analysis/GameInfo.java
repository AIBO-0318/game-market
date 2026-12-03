package kr.ac.kopo.gamemarket.analysis;

import java.time.LocalDate;

/**
 * 분석용 게임 정보 (엔티티를 메모리 캐시에 두지 않으려고 값만 복사한 것)
 */
public record GameInfo(
		long appId,
		String name,
		LocalDate releaseDate,
		int priceCents,      // 정가 (USD 센트), 무료 0
		long ownersMin,      // 추정 보유자 범위 (SteamSpy)
		long ownersMax,
		int positive,        // 긍정 리뷰 수
		int negative,        // 부정 리뷰 수
		Integer currentPlayers, // 현재 동시접속자 (Steam Web API), 데이터가 없으면 null
		String developer,
		String publisher,    // 태그 조합의 시리즈 쏠림 계산용 (OPP-002)
		String searchText    // 이름 + 설명 (소문자, 키워드 검색용)
) {

	// 추정 보유자 (범위의 가운데 값)
	public long ownersMid() {
		return (ownersMin + ownersMax) / 2;
	}

	public boolean free() {
		return priceCents == 0;
	}

	public Integer releaseYear() {
		return releaseDate == null ? null : releaseDate.getYear();
	}

	// 긍정 평가율 (0~1), 리뷰가 없으면 -1
	public double positiveRate() {
		int total = positive + negative;
		return total == 0 ? -1 : (double) positive / total;
	}

	// 추정 매출 (USD) = 보유자 x 정가 - 할인, 환불, 지역 가격, 수수료 미반영
	public double revenueMin() {
		return ownersMin * priceCents / 100.0;
	}

	public double revenueMax() {
		return ownersMax * priceCents / 100.0;
	}

	public double revenueMid() {
		return ownersMid() * priceCents / 100.0;
	}

	public String storeUrl() {
		return "https://store.steampowered.com/app/" + appId;
	}
}
