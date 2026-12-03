package kr.ac.kopo.gamemarket.review;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.CategoryCount;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Keyword;

/**
 * 플레이어 니즈 요약 (REV-003)
 * 검색한 소재의 유사 게임 상위 게임들, 또는 게임 페이지의 게임 하나의 리뷰로 뽑은 키워드
 *
 * @param liked              플레이어가 좋아하는 점 (추천 리뷰 키워드, 점수 높은 순)
 * @param disliked           플레이어가 불만인 점 (비추천 리뷰 키워드)
 * @param likedCategories    좋아하는 점 분야별 요약 (리뷰 수 많은 순)
 * @param dislikedCategories 불만인 점 분야별 요약
 * @param gameCount          리뷰가 있었던 게임 수
 * @param positiveReviews    분석한 추천 리뷰 수
 * @param negativeReviews    분석한 비추천 리뷰 수
 * @param gameNames          appId → 게임 이름 (리뷰 예시에 표시)
 * @param korean             키워드 → 한글 뜻 (사전에 있는 것만)
 * @param minReviews         리뷰가 이보다 적으면 결과를 믿기 어렵다고 표시
 * @param age                분석한 리뷰의 작성 시기 (최근 1년, 1~3년, 3년 넘음)
 */
public record PlayerNeeds(List<Keyword> liked, List<Keyword> disliked,
		List<CategoryCount> likedCategories, List<CategoryCount> dislikedCategories,
		int gameCount, int positiveReviews, int negativeReviews, Map<Long, String> gameNames,
		Map<String, String> korean, int minReviews, ReviewAge age) {

	// 분야 요약에 보여줄 분야 수, 한 줄 요약에 넣을 키워드 수
	public static final int SUMMARY_CATEGORIES = 4;
	public static final int SUMMARY_TERMS = 3;

	/**
	 * 키워드 한글 뜻 (사전에 없으면 null → 화면에 영어 그대로)
	 */
	public String ko(Keyword k) {
		return korean.get(k.term());
	}

	/**
	 * 한글이 있으면 한글, 없으면 영어 (분야 요약, 한 줄 요약용)
	 */
	public String label(String term) {
		return korean.getOrDefault(term, term);
	}

	public String gameName(long appId) {
		return gameNames.getOrDefault(appId, "appid " + appId);
	}

	public int reviewCount() {
		return positiveReviews + negativeReviews;
	}

	public boolean insufficient() {
		return reviewCount() < minReviews;
	}

	public boolean empty() {
		return liked.isEmpty() && disliked.isEmpty();
	}

	public List<CategoryCount> topLikedCategories() {
		return likedCategories.stream().limit(SUMMARY_CATEGORIES).toList();
	}

	public List<CategoryCount> topDislikedCategories() {
		return dislikedCategories.stream().limit(SUMMARY_CATEGORIES).toList();
	}

	public boolean hasCategories() {
		return !likedCategories.isEmpty() || !dislikedCategories.isEmpty();
	}

	/**
	 * 한 줄 요약: 좋아하는 점 상위 키워드 (예: "힐링, 동물, 아늑함")
	 */
	public String likedSummary() {
		return liked.stream().limit(SUMMARY_TERMS).map(k -> label(k.term())).collect(Collectors.joining(", "));
	}

	/**
	 * 한 줄 요약: 불만이 가장 많은 분야 (예: "버그, 최적화 (튕김, 고장남)"), 분야가 없으면 상위 키워드
	 */
	public String dislikedSummary() {
		if (!dislikedCategories.isEmpty()) {
			CategoryCount top = dislikedCategories.get(0);
			return top.category().getLabel() + " (" + categoryTerms(top) + ")";
		}
		return disliked.stream().limit(SUMMARY_TERMS).map(k -> label(k.term())).collect(Collectors.joining(", "));
	}

	/**
	 * 분야의 대표 키워드 (한글이 있으면 한글)
	 */
	public String categoryTerms(CategoryCount c) {
		return c.terms().stream().map(this::label).collect(Collectors.joining(", "));
	}

	/**
	 * 화면 막대 길이 (0~100): 두 목록에서 가장 많이 나온 키워드의 비율을 100으로
	 */
	public long barPercent(Keyword k) {
		double max = Stream.concat(liked.stream(), disliked.stream()).mapToDouble(Keyword::rate).max().orElse(0);
		return max == 0 ? 0 : Math.round(k.rate() / max * 100);
	}

	/**
	 * 분야 막대 길이 (0~100): 두 분야 목록에서 가장 큰 비율을 100으로
	 */
	public long categoryBarPercent(CategoryCount c) {
		double max = Stream.concat(likedCategories.stream(), dislikedCategories.stream())
				.mapToDouble(CategoryCount::rate).max().orElse(0);
		return max == 0 ? 0 : Math.round(c.rate() / max * 100);
	}
}
