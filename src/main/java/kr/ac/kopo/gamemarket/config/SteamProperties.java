package kr.ac.kopo.gamemarket.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml / application-secret.yml 의 steam.* 설정값
 */
@ConfigurationProperties(prefix = "steam")
public record SteamProperties(
		String apiKey,       // Steam Web API 키 (앱 목록 조회 등에 필요)
		String storeUrl,     // 스토어 API (게임 상세, 리뷰 요약) - 키 불필요
		String webApiUrl,    // Steam Web API
		String steamspyUrl   // SteamSpy API (태그 투표수, 추정 보유자 수) - 키 불필요
) {

	public boolean hasApiKey() {
		return apiKey != null && !apiKey.isBlank();
	}
}
