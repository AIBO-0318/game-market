package kr.ac.kopo.gamemarket.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml 의 collect.* 설정값 (새벽 자동 수집)
 */
@ConfigurationProperties(prefix = "collect")
public record CollectProperties(Auto auto) {

	/**
	 * @param enabled     자동 수집 사용 여부
	 * @param cron          실행 시각 (초 분 시 일 월 요일, 기본 매일 03:00)
	 * @param seedRetryCron 새벽에 목록 갱신만 실패한 날 목록 갱신을 다시 시도할 시각 (기본 매일 07:30)
	 * @param seedPages     목록 갱신할 SteamSpy 페이지 수 (1페이지 1,000개)
	 * @param refreshDays   상세 정보를 다시 받을 기준 (이 일수가 지난 게임)
	 */
	public record Auto(boolean enabled, String cron, String seedRetryCron, int seedPages, int refreshDays) {
	}
}
