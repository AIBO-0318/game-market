package kr.ac.kopo.gamemarket.review;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Background;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Keyword;
import kr.ac.kopo.gamemarket.review.ReviewKeywordExtractor.Result;

/**
 * 리뷰 키워드 추출 (REV-002)
 *
 * IDF 기준 통계(Background)는 전체 리뷰의 1/8 표본(약 11만 개)으로 만들어 메모리에 보관
 * (전체로 만들어도 IDF 값 차이가 0.02 이내인데 시간은 8배 걸림)
 * 리뷰 수가 바뀌면(수집) 다음 요청 때 다시 만듦
 */
@Service
public class ReviewKeywordService {

	private static final Logger log = LoggerFactory.getLogger(ReviewKeywordService.class);

	static final int SAMPLE = 8;

	// 플레이어 니즈: 그룹마다 키워드 수
	public static final int NEEDS_KEYWORDS = 10;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private KeywordDictionary dictionary;

	// 다른 스레드에서 부를 때는 @Transactional이 적용되지 않아 직접 트랜잭션을 염 (Stream 조회는 트랜잭션 필요)
	@Autowired
	private TransactionTemplate transactionTemplate;

	private volatile Background background;
	private long loadedCount = -1;

	/**
	 * 여러 게임의 리뷰를 합쳐 추천, 비추천 키워드 추출
	 * @param excludeWords 제외할 단어 (ReviewKeywordExtractor.words()로 만든 것, 예: 게임 이름)
	 * @param limit        그룹마다 키워드 수
	 */
	@Transactional(readOnly = true)
	public Result extract(Collection<Long> appIds, Set<String> excludeWords, int limit) {
		return extract(appIds.isEmpty() ? List.of() : reviewRepository.findTexts(appIds), excludeWords, limit);
	}

	private Result extract(List<ReviewText> reviews, Set<String> excludeWords, int limit) {
		if (reviews.isEmpty()) {
			return new Result(List.of(), List.of(), 0, 0, 0, List.of(), List.of());
		}
		return ReviewKeywordExtractor.extract(reviews, background(), excludeWords, limit, dictionary::category);
	}

	/**
	 * 플레이어 니즈 (REV-003): 좋아하는 점, 불만인 점 각 10개 + 분야별 요약 + 리뷰 작성 시기
	 * @param gameNames    분석할 게임 appId → 이름 (검색 결과 유사 게임 상위, 또는 게임 페이지의 게임 하나)
	 * @param excludeWords 제외할 단어 (게임 이름, 검색한 소재 자체)
	 * @param minReviews   리뷰가 이보다 적으면 화면에 "리뷰 부족" 표시
	 */
	@Transactional(readOnly = true)
	public PlayerNeeds playerNeeds(Map<Long, String> gameNames, Set<String> excludeWords, int minReviews) {
		List<ReviewText> reviews = gameNames.isEmpty() ? List.of() : reviewRepository.findTexts(gameNames.keySet());
		Result r = extract(reviews, excludeWords, NEEDS_KEYWORDS);
		// 한글 뜻: 키워드 목록과 분야 요약의 대표 키워드 모두
		Map<String, String> korean = new HashMap<>();
		Stream.concat(
				Stream.concat(r.positive().stream(), r.negative().stream()).map(Keyword::term),
				Stream.concat(r.positiveCategories().stream(), r.negativeCategories().stream())
						.flatMap(c -> c.terms().stream()))
				.forEach(term -> {
					String ko = dictionary.korean(term);
					if (ko != null) {
						korean.put(term, ko);
					}
				});
		return new PlayerNeeds(r.positive(), r.negative(), r.positiveCategories(), r.negativeCategories(),
				r.gameCount(), r.positiveReviews(), r.negativeReviews(), gameNames, korean, minReviews,
				ReviewAge.of(reviews, LocalDateTime.now()));
	}

	/**
	 * IDF 기준 통계 (리뷰 수가 바뀌었으면 다시 만듦)
	 */
	@Transactional(readOnly = true)
	public synchronized Background background() {
		long count = reviewRepository.count();
		if (background == null || count != loadedCount) {
			long start = System.currentTimeMillis();
			try (Stream<String> contents = reviewRepository.streamSampleContents(SAMPLE)) {
				background = Background.of(contents::iterator);
			}
			loadedCount = count;
			log.info("리뷰 IDF 통계: 표본 리뷰 {}개, 단어 {}개 ({}ms)", background.documents(), background.df().size(),
					System.currentTimeMillis() - start);
		}
		return background;
	}

	/**
	 * 앱이 뜬 뒤 미리 만들어 둠 (첫 검색이 5초쯤 느려지지 않게, 별도 스레드)
	 */
	@EventListener(ApplicationReadyEvent.class)
	public void warmUp() {
		Thread thread = new Thread(() -> {
			try {
				transactionTemplate.executeWithoutResult(status -> background());
			} catch (RuntimeException e) {
				log.warn("리뷰 IDF 통계 미리 만들기 실패: {}", e.getMessage());
			}
		}, "review-idf-warmup");
		thread.setDaemon(true);
		thread.start();
	}
}
