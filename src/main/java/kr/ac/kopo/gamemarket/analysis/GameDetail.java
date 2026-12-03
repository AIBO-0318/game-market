package kr.ac.kopo.gamemarket.analysis;

import java.util.List;

import kr.ac.kopo.gamemarket.review.PlayerNeeds;

/**
 * 게임 페이지 (/games/{appId}) 데이터
 *
 * @param game        게임 정보 (가격, 보유자, 긍정률 ...)
 * @param tags        대표 태그 (가중치 높은 순)
 * @param description 스토어 짧은 설명 (Steam에 한국어 설명이 있으면 한국어, 없으면 영어, 둘 다 없으면 null)
 * @param descriptionKorean description이 한국어 설명인지 (아니면 화면에 "영어 원문" 표시)
 * @param needs       이 게임 리뷰로 뽑은 플레이어 니즈
 */
public record GameDetail(GameInfo game, List<String> tags, String description, boolean descriptionKorean,
		PlayerNeeds needs) {
}
