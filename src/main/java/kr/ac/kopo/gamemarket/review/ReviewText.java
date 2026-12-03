package kr.ac.kopo.gamemarket.review;

import java.time.LocalDateTime;

/**
 * 키워드 추출용 리뷰 (게임, 추천 여부, 본문, 작성 시각만)
 * ReviewRepository.findTexts 에서 엔티티 대신 바로 이 값으로 읽음
 * 작성 시각은 플레이어 니즈의 리뷰 작성 시기 표시(ReviewAge)에 씀
 */
public record ReviewText(long appId, boolean votedUp, String content, LocalDateTime writtenAt) {

	// 작성 시각이 필요 없을 때 (키워드 추출 테스트)
	public ReviewText(long appId, boolean votedUp, String content) {
		this(appId, votedUp, content, null);
	}
}
