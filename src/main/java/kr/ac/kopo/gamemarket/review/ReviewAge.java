package kr.ac.kopo.gamemarket.review;

import java.time.LocalDateTime;
import java.util.Collection;

/**
 * 플레이어 니즈에 쓴 리뷰의 작성 시기 (REV-003)
 * 리뷰를 "도움이 됨" 순으로 받아서 오래된 리뷰가 많음 (전체의 약 66%가 3년 넘음)
 * → 지금 버전에서는 이미 고쳐진 불만일 수 있다고 화면에 알림
 *
 * @param recent 최근 1년 안에 쓴 리뷰 수
 * @param middle 1년 전 ~ 3년 전에 쓴 리뷰 수
 * @param old    3년보다 전에 쓴 리뷰 수
 */
public record ReviewAge(int recent, int middle, int old) {

	// 3년 넘은 리뷰가 이 비율 이상이면 "고쳐진 불만일 수 있음" 안내
	public static final double OLD_WARN = 0.3;

	/**
	 * 리뷰 묶음의 작성 시기 집계 (작성일 모르는 리뷰, 분석에서 뺀 체크리스트 양식 리뷰는 세지 않음)
	 * @param now 기준 시각 (테스트에서 고정하려고 인자로 받음)
	 */
	public static ReviewAge of(Collection<ReviewText> reviews, LocalDateTime now) {
		LocalDateTime oneYearAgo = now.minusYears(1);
		LocalDateTime threeYearsAgo = now.minusYears(3);
		int recent = 0;
		int middle = 0;
		int old = 0;
		for (ReviewText r : reviews) {
			if (r.writtenAt() == null || ReviewKeywordExtractor.isChecklist(r.content())) {
				continue;
			}
			if (!r.writtenAt().isBefore(oneYearAgo)) {
				recent++;
			} else if (!r.writtenAt().isBefore(threeYearsAgo)) {
				middle++;
			} else {
				old++;
			}
		}
		return new ReviewAge(recent, middle, old);
	}

	public int total() {
		return recent + middle + old;
	}

	public double recentRate() {
		return rate(recent);
	}

	public double middleRate() {
		return rate(middle);
	}

	public double oldRate() {
		return rate(old);
	}

	/**
	 * 3년 넘은 리뷰가 많아서 안내 문장을 보여줄지
	 */
	public boolean oldWarning() {
		return total() > 0 && oldRate() >= OLD_WARN;
	}

	private double rate(int count) {
		return total() == 0 ? 0 : (double) count / total();
	}
}
