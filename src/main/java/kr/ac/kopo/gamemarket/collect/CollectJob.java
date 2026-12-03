package kr.ac.kopo.gamemarket.collect;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;

import jakarta.annotation.PreDestroy;
import kr.ac.kopo.gamemarket.analysis.GameDataCache;
import kr.ac.kopo.gamemarket.game.GameRepository;
import kr.ac.kopo.gamemarket.opportunity.OpportunityService;
import kr.ac.kopo.gamemarket.opportunity.TagPairCalculator;

/**
 * Steam 데이터 수집 작업 (백그라운드 스레드 1개에서 실행)
 *
 * 1단계 목록 수집: SteamSpy all 페이지(1000개씩) → 게임 기본 정보
 * 2단계 상세 수집: 게임마다 SteamSpy 상세(태그) + 스토어 상세(출시일, 장르, 설명) + 현재 동시접속자 수
 * 동시접속자 갱신: 분석 대상 게임의 현재 동시접속자 수만 다시 받음 (Steam Web API)
 * 리뷰 수집: 분석 대상 게임마다 추천 리뷰 50개, 비추천 리뷰 50개 (Steam Web API, 영어, "도움이 됨" 순)
 * 자동 수집: 매일 새벽(CollectScheduler) 목록 갱신 → 상세 미수집 → 오래된 상세 재수집 → 리뷰 수집 → 동시접속자 갱신
 *           → 태그 조합 통계 갱신을 차례로 실행
 *           목록 갱신만 실패했으면 아침(CollectScheduler, 기본 07:30)에 목록 갱신과 태그 조합 통계만 다시 실행
 *
 * 한 번에 하나의 작업만 실행, 중지 요청 시 현재 게임까지만 처리하고 멈춤
 * 상세 수집은 완료된 게임을 건너뛰므로 중간에 멈춰도 다시 시작하면 이어서 진행
 */
@Component
public class CollectJob {

	private static final Logger log = LoggerFactory.getLogger(CollectJob.class);

	// 호출 간격 (API 제한보다 약간 여유 있게)
	private static final long STORE_INTERVAL_MS = 1_600;     // 스토어: 5분 200회
	private static final long SPY_DETAIL_INTERVAL_MS = 1_100; // SteamSpy 상세: 초당 1회
	private static final long SPY_ALL_INTERVAL_MS = 61_000;   // SteamSpy 목록: 60초 1회
	private static final int SPY_PAGE_SIZE = 1_000;           // SteamSpy 목록 1페이지 게임 수
	private static final long WEB_API_INTERVAL_MS = 300;      // Steam Web API: 하루 10만 회
	private static final long REVIEW_INTERVAL_MS = 300;       // 리뷰 API (Steam Web API, 응답 50개 약 60KB라 1회 약 0.6초)
	static final int REVIEWS_PER_TYPE = GameCollectService.REVIEWS_PER_TYPE;
	private static final long RATE_LIMIT_WAIT_MS = 60_000;    // 429 응답 시 대기
	private static final long SERVER_ERROR_WAIT_MS = 10_000;  // 502 등 Steam 서버 일시 오류 시 대기
	private static final int MAX_RETRY = 3;

	private static final String AUTO = "자동 수집";
	private static final String SEED_RETRY = "목록 갱신 다시 시도";
	private static final DateTimeFormatter HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm");

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");

	@Autowired
	private SteamApiClient steamApiClient;

	@Autowired
	private GameCollectService gameCollectService;

	@Autowired
	private GameRepository gameRepository;

	@Autowired
	private GameDataCache gameDataCache;

	@Autowired
	private OpportunityService opportunityService;

	@Autowired
	private CollectRunRepository collectRunRepository;

	private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "steam-collect");
		t.setDaemon(true);
		return t;
	});

	private final AtomicBoolean running = new AtomicBoolean(false);
	private volatile boolean stopRequested;

	// 진행 상황
	private volatile String phase = "대기";
	private volatile int processed;
	private volatile int total;
	private volatile int errorCount;
	private volatile String current;
	private volatile LocalDateTime startedAt;
	private volatile LocalDateTime finishedAt;
	private final Deque<String> logs = new ArrayDeque<>();
	private volatile String resultSummary;  // 작업 종료 로그에 쓸 결과 (자동 수집처럼 단계가 여러 개일 때)
	private volatile String lastSeedSkipped = ""; // 목록 수집에서 건너뛴 페이지 (" ([3, 4]페이지 건너뜀)", 없으면 빈 문자열)
	private volatile boolean autoByButton;  // 이번 자동 수집을 버튼으로 실행했는지
	private volatile String autoSeedFailure; // 이번 자동 수집에서 목록 갱신이 실패한 이유 (성공했으면 null)
	private volatile Long seedRetryRunId;    // 아침에 목록 갱신을 다시 시도할 자동 수집 기록 id (없으면 null)

	// 마지막 호출 시각 (호출 간격 계산용)
	private long lastStoreCall;
	private long lastSpyDetailCall;
	private long lastSpyAllCall;
	private long lastWebApiCall;
	private long lastReviewCall;

	/**
	 * 1단계 시작 - 이미 실행 중이면 false
	 */
	public boolean startSeed(int pages) {
		return start("목록 수집", pages, () -> runSeed(pages));
	}

	/**
	 * 2단계 시작 - 이미 실행 중이면 false
	 */
	public boolean startDetail(int limit) {
		return start("상세 수집", 0, () -> runDetail(limit));
	}

	/**
	 * 동시접속자 갱신 시작 - 이미 실행 중이면 false
	 */
	public boolean startPlayers() {
		return start("동시접속자 갱신", 0, this::runPlayers);
	}

	/**
	 * 리뷰 수집 시작 (리뷰를 아직 안 받은 게임만) - 이미 실행 중이면 false
	 */
	public boolean startReviews(int limit) {
		return start("리뷰 수집", 0, () -> runReviews(limit));
	}

	/**
	 * 태그 조합 통계 갱신 시작 (OPP-001, API 호출 없이 DB 데이터로 계산) - 이미 실행 중이면 false
	 */
	public boolean startTagPairs() {
		return start("태그 조합 통계 갱신", 0, this::runTagPairs);
	}

	/**
	 * 자동 수집 시작 - 수동 수집이 실행 중이면 그날은 건너뜀
	 * @param byButton 관리자가 "지금 자동 수집 실행" 버튼으로 실행했는지 (마지막 결과에 표시)
	 */
	public boolean startAuto(int seedPages, int refreshDays, boolean byButton) {
		boolean started = start(AUTO, 0, () -> runAuto(seedPages, refreshDays));
		if (started) {
			autoByButton = byButton;
			seedRetryRunId = null; // 이번 자동 수집이 끝나면 다시 정함
		} else if (!byButton) {
			LocalDateTime now = LocalDateTime.now();
			saveRun(new CollectRun(now, now, "건너뜀", "건너뜀 (다른 수집 작업이 실행 중)", false));
			addLog("자동 수집 건너뜀 - 다른 수집 작업이 실행 중입니다.");
		}
		return started;
	}

	/**
	 * 마지막 자동 수집 결과 (DB에 남기므로 앱을 다시 켜도 유지, 없으면 null)
	 */
	public String getLastAutoResult() {
		return collectRunRepository.findTopByOrderByStartedAtDesc().map(CollectRun::toText).orElse(null);
	}

	// 실행 기록 저장 (실패해도 수집 결과에는 영향 없게 로그만 남김, 저장 못 하면 null)
	private CollectRun saveRun(CollectRun run) {
		try {
			return collectRunRepository.save(run);
		} catch (RuntimeException e) {
			log.warn("자동 수집 기록 저장 실패", e);
			return null;
		}
	}

	// 실행 기록의 결과 문구 뒤에 덧붙임 (아침 목록 갱신 다시 시도 결과, 실패해도 로그만)
	private void appendRunResult(long runId, String note) {
		try {
			collectRunRepository.findById(runId).ifPresent(run -> {
				run.appendResult(" / " + note);
				collectRunRepository.save(run);
			});
		} catch (RuntimeException e) {
			log.warn("자동 수집 기록 덧붙이기 실패", e);
		}
	}

	public void stop() {
		if (running.get()) {
			stopRequested = true;
			addLog("중지 요청 - 현재 항목까지 처리 후 멈춥니다.");
		}
	}

	public boolean isRunning() {
		return running.get();
	}

	private boolean start(String phaseName, int totalCount, Runnable task) {
		if (!running.compareAndSet(false, true)) {
			return false;
		}
		stopRequested = false;
		phase = phaseName;
		processed = 0;
		total = totalCount;
		errorCount = 0;
		current = null;
		startedAt = LocalDateTime.now();
		finishedAt = null;
		resultSummary = null;
		addLog(phaseName + " 시작");

		executor.submit(() -> {
			String result;
			try {
				task.run();
				String detail = resultSummary != null ? resultSummary : "처리 " + processed + "건, 오류 " + errorCount + "건";
				result = (stopRequested ? "중지됨" : "완료") + " (" + detail + ")";
			} catch (Exception e) {
				log.error("{} 실패", phaseName, e);
				result = "실패: " + shortMessage(e);
			}
			addLog(phaseName + " " + result);

			current = null;
			finishedAt = LocalDateTime.now();
			if (AUTO.equals(phaseName)) {
				String status = result.startsWith("실패") ? "실패" : stopRequested ? "중지됨" : "완료";
				CollectRun saved = saveRun(new CollectRun(startedAt, finishedAt, status, result, autoByButton));
				// 목록 갱신만 실패하고 나머지 단계는 끝났으면 아침에 목록 갱신을 다시 시도 (CollectScheduler.retrySeed)
				seedRetryRunId = saved != null && "완료".equals(status) && autoSeedFailure != null ? saved.getId() : null;
			}
			// 보유자, 동시접속자처럼 개수가 그대로인 값도 바뀌었으므로 분석 데이터를 다시 읽게 함
			gameDataCache.invalidate();
			running.set(false);
		});
		return true;
	}

	// ===== 1단계: 목록 수집 =====
	/**
	 * SteamSpy 목록을 페이지마다 저장
	 * 응답 이상인 페이지, 재시도해도 실패한 페이지는 건너뛰고 다음 페이지를 받음
	 * (2026-11-13 확인: SteamSpy 장애 중 3, 4페이지만 깨지고 5페이지 이후는 정상이었음)
	 * 연속 2페이지가 실패하면 SteamSpy 전체 장애로 보고 중단
	 * @return 저장한 페이지 수
	 */
	private int runSeed(int pages) {
		// 이미 받은 순위 범위(게임 수 / 1,000페이지)의 페이지만 새 게임 비율을 검사
		long knownGames = gameRepository.count();
		int savedPages = 0;
		List<Integer> skippedPages = new ArrayList<>();
		int failedInRow = 0;
		for (int page = 0; page < pages && !stopRequested; page++) {
			current = (page + 1) + " / " + pages + " 페이지";
			final int p = page;

			waitInterval(lastSpyAllCall, SPY_ALL_INTERVAL_MS);
			if (stopRequested) {
				break; // 60초 대기 중에 중지하면 다음 페이지를 받지 않음
			}
			Map<String, Object> result;
			try {
				result = callWithRetry(() -> steamApiClient.getSteamSpyAll(p));
			} catch (RuntimeException e) {
				lastSpyAllCall = System.currentTimeMillis();
				errorCount++;
				skippedPages.add(page + 1);
				failedInRow++;
				if (failedInRow >= 2) {
					throw new IllegalStateException("연속 2페이지 실패 (" + shortMessage(e) + ") - 목록 갱신 중단", e);
				}
				addLog((page + 1) + "페이지 실패 (" + shortMessage(e) + ") - 건너뛰고 다음 페이지");
				processed = page + 1;
				continue;
			}
			lastSpyAllCall = System.currentTimeMillis();
			failedInRow = 0;

			if (result == null || result.isEmpty()) {
				addLog((page + 1) + "페이지: 데이터 없음 - 목록 끝");
				break;
			}
			boolean checkNewRatio = (long) page * SPY_PAGE_SIZE < knownGames;
			GameCollectService.SeedPageResult saved = gameCollectService.saveSeedPage(result.values(), checkNewRatio);
			processed = page + 1;
			if (saved.suspicious()) {
				// 순위가 깨진 페이지로 보고 이 페이지만 저장하지 않음 (기존 값 유지)
				errorCount++;
				skippedPages.add(page + 1);
				int percent = saved.newCount() * 100 / saved.entries();
				addLog((page + 1) + "페이지 응답 이상 (" + saved.entries() + "개 중 처음 보는 게임 "
						+ saved.newCount() + "개, " + percent + "%) - 저장하지 않고 다음 페이지");
				continue;
			}
			savedPages++;
			addLog((page + 1) + "페이지: " + saved.entries() + "개 중 신규 " + saved.added() + "개 저장"
					+ (saved.skippedSmall() > 0 ? " (보유자 5만 미만 " + saved.skippedSmall() + "개 제외)" : ""));
		}
		lastSeedSkipped = skippedPages.isEmpty() ? "" : " (" + skippedPages + "페이지 건너뜀)";
		resultSummary = savedPages + "페이지 저장" + lastSeedSkipped + ", 오류 " + errorCount + "건";
		return savedPages;
	}

	// ===== 2단계: 상세 수집 =====
	private void runDetail(int limit) {
		List<Long> appIds = gameRepository.findPendingAppIds(PageRequest.of(0, limit));
		total = appIds.size();
		if (appIds.isEmpty()) {
			addLog("상세 수집할 게임이 없습니다. 목록 수집을 먼저 실행하세요.");
			return;
		}
		collectDetails(appIds);
	}

	// 게임마다 SteamSpy 상세 + 스토어 상세 + 동시접속자 (실패한 게임은 건너뛰고 계속)
	private void collectDetails(List<Long> appIds) {
		for (Long appId : appIds) {
			if (stopRequested) {
				break;
			}
			current = "appid " + appId;
			try {
				waitInterval(lastSpyDetailCall, SPY_DETAIL_INTERVAL_MS);
				Map<String, Object> spy = callWithRetry(() -> steamApiClient.getSteamSpyDetails(appId));
				lastSpyDetailCall = System.currentTimeMillis();

				waitInterval(lastStoreCall, STORE_INTERVAL_MS);
				Map<String, Object> store = callWithRetry(() -> steamApiClient.getAppDetails(appId));
				lastStoreCall = System.currentTimeMillis();

				String name = gameCollectService.saveDetail(appId, spy, store);
				current = name + " (" + appId + ")";
				if (store == null) {
					addLog(name + ": 스토어 정보 없음 (SteamSpy 정보만 저장)");
				}
				collectPlayers(appId);
			} catch (Exception e) {
				errorCount++;
				log.warn("상세 수집 실패 appid={}", appId, e);
				addLog("appid " + appId + " 실패: " + shortMessage(e) + " (다음 상세 수집 때 다시 시도)");
			}
			processed++;
		}
	}

	// ===== 자동 수집 (매일 새벽) =====
	private void runAuto(int seedPages, int refreshDays) {
		List<String> summary = new ArrayList<>();
		autoSeedFailure = null;

		step("목록 갱신", seedPages);
		try {
			int savedPages = runSeed(seedPages);
			summary.add(seedSummary(savedPages, lastSeedSkipped, null));
		} catch (RuntimeException e) {
			// 목록 갱신이 실패해도(SteamSpy 장애 등) 이미 있는 목록으로 나머지 단계는 진행하고, 아침에 목록 갱신만 다시 시도
			errorCount++;
			autoSeedFailure = shortMessage(e);
			log.warn("자동 수집 목록 갱신 실패", e);
			addLog("목록 갱신 실패 (" + autoSeedFailure + ") - 기존 목록으로 다음 단계 진행, 아침에 목록 갱신만 다시 시도");
			summary.add(seedSummary(null, "", autoSeedFailure));
		}

		if (!stopRequested) {
			List<Long> pending = gameRepository.findPendingAppIds(PageRequest.of(0, 20_000));
			step("상세 수집", pending.size());
			collectDetails(pending);
			summary.add("새 게임 상세 " + processed + "개");
		}

		if (!stopRequested) {
			List<Long> stale = gameRepository.findStaleAppIds(LocalDateTime.now().minusDays(refreshDays));
			step("상세 재수집 (" + refreshDays + "일 지난 게임)", stale.size());
			collectDetails(stale);
			summary.add("상세 재수집 " + processed + "개");
		}

		if (!stopRequested) {
			List<Long> targets = new ArrayList<>(gameRepository.findReviewPendingAppIds(PageRequest.of(0, 20_000)));
			targets.addAll(gameRepository.findReviewStaleAppIds(LocalDateTime.now().minusDays(refreshDays)));
			step("리뷰 수집 (새 게임, " + refreshDays + "일 지난 게임)", targets.size());
			collectReviews(targets);
			summary.add("리뷰 " + processed + "개 게임");
		}

		if (!stopRequested) {
			step("동시접속자 갱신", 0);
			runPlayers();
			summary.add("동시접속자 " + processed + "개");
		}

		// 마지막에 오늘 수집한 값으로 태그 조합 통계를 다시 계산 (실패해도 앞 단계 결과는 그대로)
		if (!stopRequested) {
			step("태그 조합 통계 갱신", 0);
			try {
				OpportunityService.RecalcResult r = runTagPairs();
				summary.add("태그 조합 " + r.pairCount() + "개");
			} catch (RuntimeException e) {
				errorCount++;
				log.warn("자동 수집 태그 조합 통계 실패", e);
				addLog("태그 조합 통계 실패 (" + shortMessage(e) + ") - 이전 통계 유지");
				summary.add("태그 조합 통계 실패");
			}
		}

		resultSummary = String.join(", ", summary) + ", 오류 " + errorCount + "건";
	}

	/**
	 * 자동 수집 기록(GM_COLLECT_RUN)의 목록 갱신 결과 문구, 실패 이유까지 남겨 나중에 원인을 볼 수 있게 함
	 * @param savedPages 저장한 페이지 수 (실패했으면 null)
	 * @param failure 실패 이유 (성공했으면 null)
	 */
	static String seedSummary(Integer savedPages, String skipped, String failure) {
		if (failure == null) {
			return "목록 " + savedPages + "페이지" + skipped;
		}
		return "목록 갱신 실패 (" + failure + ")";
	}

	// ===== 아침 목록 갱신 다시 시도 =====
	/**
	 * 새벽 자동 수집에서 목록 갱신만 실패했으면 목록 갱신을 다시 시도 (CollectScheduler, 기본 매일 07:30)
	 * 새벽 3~5시에는 SteamSpy가 "Too many connections"로 계속 거절함 (2026-11-17부터 이레 연속, 같은 날 오전에는 정상,
	 * 예전처럼 같은 실행 안에서 1시간 반 뒤 다시 시도해도 아직 그 시간대라 한 번도 성공하지 못했음)
	 * 성공하면 갱신된 보유자로 태그 조합 통계를 다시 계산하고, 새로 들어온 게임의 상세는 다음 새벽 자동 수집에서 받음
	 * 결과는 그날 새벽 자동 수집 기록 뒤에 덧붙임
	 * @return 다시 시도할 것이 없거나 다른 수집이 실행 중이면 false
	 */
	public boolean startSeedRetry(int seedPages) {
		Long runId = seedRetryRunId;
		if (runId == null) {
			return false;
		}
		boolean started = start(SEED_RETRY, seedPages, () -> runSeedRetry(runId, seedPages));
		if (started) {
			seedRetryRunId = null; // 하루 한 번만 (또 실패하면 다음 새벽 자동 수집에서 다시 받음)
		} else {
			addLog(SEED_RETRY + " 건너뜀 - 다른 수집 작업이 실행 중입니다.");
		}
		return started;
	}

	private void runSeedRetry(long runId, int seedPages) {
		String time = LocalDateTime.now().format(HOUR_MINUTE);
		int savedPages;
		try {
			savedPages = runSeed(seedPages);
		} catch (RuntimeException e) {
			appendRunResult(runId, seedRetryNote(time, null, "", null, shortMessage(e)));
			throw e;
		}
		String skipped = lastSeedSkipped;
		Integer pairCount = null;
		if (!stopRequested) {
			try {
				pairCount = runTagPairs().pairCount();
			} catch (RuntimeException e) {
				errorCount++;
				log.warn("목록 갱신 다시 시도 뒤 태그 조합 통계 실패", e);
				addLog("태그 조합 통계 실패 (" + shortMessage(e) + ") - 이전 통계 유지");
			}
		}
		String note = seedRetryNote(time, savedPages, skipped, pairCount, null);
		appendRunResult(runId, note);
		resultSummary = note + ", 오류 " + errorCount + "건";
	}

	/**
	 * 아침 목록 갱신 다시 시도 결과 문구 (새벽 자동 수집 기록 뒤에 " / "로 이어 붙임)
	 * @param pairCount 다시 계산한 태그 조합 수 (계산하지 못했으면 null)
	 * @param failure 실패 이유 (성공했으면 null)
	 */
	static String seedRetryNote(String time, Integer savedPages, String skipped, Integer pairCount, String failure) {
		if (failure != null) {
			return time + " 목록 갱신 다시 시도 실패 (" + failure + ")";
		}
		return time + " 목록 갱신 다시 시도 성공 (목록 " + savedPages + "페이지" + skipped
				+ (pairCount != null ? ", 태그 조합 " + pairCount + "개" : "") + ")";
	}

	// ===== 태그 조합 통계 갱신 (OPP-001) =====
	private OpportunityService.RecalcResult runTagPairs() {
		current = "조합 계산, 저장 중";
		OpportunityService.RecalcResult r = opportunityService.recalculateTagPairs();
		addLog("태그 조합 " + r.pairCount() + "개 저장 (게임 " + r.gameCount() + "개, 게임 " + TagPairCalculator.MIN_GAMES
				+ "개 미만 조합 제외, " + (r.millis() / 1000.0) + "초)");
		addLog("기회 점수 1위: " + r.best());
		resultSummary = "태그 조합 " + r.pairCount() + "개";
		return r;
	}

	// 자동 수집의 다음 단계로 (진행률은 단계마다 새로 셈, 오류 수는 누적)
	private void step(String name, int stepTotal) {
		phase = AUTO + ": " + name;
		processed = 0;
		total = stepTotal;
		current = null;
		addLog(phase + " 시작" + (stepTotal > 0 ? " (대상 " + stepTotal + ")" : ""));
	}

	// ===== 동시접속자 갱신 =====
	private void runPlayers() {
		List<Long> appIds = gameRepository.findAnalyzableAppIds();
		total = appIds.size();
		if (appIds.isEmpty()) {
			addLog("갱신할 게임이 없습니다. 상세 수집을 먼저 실행하세요.");
			return;
		}

		int noData = 0;
		for (Long appId : appIds) {
			if (stopRequested) {
				break;
			}
			current = "appid " + appId;
			try {
				if (collectPlayers(appId) == null) {
					noData++;
				}
			} catch (Exception e) {
				errorCount++;
				log.warn("동시접속자 갱신 실패 appid={}", appId, e);
				addLog("appid " + appId + " 실패: " + shortMessage(e));
			}
			processed++;
		}
		addLog("동시접속자 데이터가 없는 게임 " + noData + "개 (값을 비워 둠)");
	}

	// ===== 리뷰 수집 =====
	private void runReviews(int limit) {
		List<Long> appIds = gameRepository.findReviewPendingAppIds(PageRequest.of(0, limit));
		total = appIds.size();
		if (appIds.isEmpty()) {
			addLog("리뷰를 받을 게임이 없습니다. 상세 수집을 먼저 실행하거나, 이미 모두 받은 상태입니다.");
			return;
		}
		collectReviews(appIds);
	}

	// 게임마다 추천, 비추천 리뷰를 받아 저장 (실패한 게임은 건너뛰고 다음 리뷰 수집 때 다시 시도)
	private void collectReviews(List<Long> appIds) {
		int saved = 0;
		for (Long appId : appIds) {
			if (stopRequested) {
				break;
			}
			current = "appid " + appId;
			try {
				waitInterval(lastReviewCall, REVIEW_INTERVAL_MS);
				List<Map<String, Object>> positive = callWithRetry(
						() -> steamApiClient.getReviews(appId, SteamApiClient.REVIEW_POSITIVE, REVIEWS_PER_TYPE));
				lastReviewCall = System.currentTimeMillis();

				waitInterval(lastReviewCall, REVIEW_INTERVAL_MS);
				List<Map<String, Object>> negative = callWithRetry(
						() -> steamApiClient.getReviews(appId, SteamApiClient.REVIEW_NEGATIVE, REVIEWS_PER_TYPE));
				lastReviewCall = System.currentTimeMillis();

				saved += gameCollectService.saveReviews(appId, positive, negative);
			} catch (Exception e) {
				errorCount++;
				log.warn("리뷰 수집 실패 appid={}", appId, e);
				addLog("appid " + appId + " 리뷰 실패: " + shortMessage(e) + " (다음 리뷰 수집 때 다시 시도)");
			}
			processed++;
		}
		addLog("리뷰 " + saved + "개 저장 (게임 " + processed + "개)");
	}

	// 동시접속자 수를 받아 저장 (데이터가 없으면 null 저장)
	private Integer collectPlayers(long appId) {
		waitInterval(lastWebApiCall, WEB_API_INTERVAL_MS);
		Integer players = callWithRetry(() -> steamApiClient.getCurrentPlayers(appId));
		lastWebApiCall = System.currentTimeMillis();
		gameCollectService.savePlayers(appId, players);
		return players;
	}

	/**
	 * 요청 제한(429, 403)이면 60초, Steam 서버 일시 오류(502 등 5xx)면 10초 기다렸다가 재시도
	 */
	private <T> T callWithRetry(Supplier<T> call) {
		for (int attempt = 1; ; attempt++) {
			try {
				return call.get();
			} catch (HttpClientErrorException e) {
				int code = e.getStatusCode().value();
				boolean limited = code == HttpStatus.TOO_MANY_REQUESTS.value()
						|| code == HttpStatus.FORBIDDEN.value(); // 스토어는 제한 시 403을 주기도 함
				if (!limited || attempt >= MAX_RETRY || stopRequested) {
					throw e;
				}
				addLog("요청 제한(" + code + ") - 60초 대기 후 재시도 " + attempt + "/" + (MAX_RETRY - 1));
				sleep(RATE_LIMIT_WAIT_MS);
			} catch (HttpServerErrorException e) {
				if (attempt >= MAX_RETRY || stopRequested) {
					throw e;
				}
				addLog("Steam 서버 오류(" + e.getStatusCode().value() + ") - 10초 대기 후 재시도 " + attempt + "/" + (MAX_RETRY - 1));
				sleep(SERVER_ERROR_WAIT_MS);
			} catch (SteamResponseException e) {
				// 200인데 JSON이 아닌 응답 (SteamSpy 서버 장애 등) - 잠시 뒤 다시 시도
				if (attempt >= MAX_RETRY || stopRequested) {
					throw e;
				}
				addLog("서버 응답 오류(" + e.getMessage() + ") - 60초 대기 후 재시도 " + attempt + "/" + (MAX_RETRY - 1));
				sleep(RATE_LIMIT_WAIT_MS);
			}
		}
	}

	// 오류 메시지는 첫 줄만, 너무 길면 자름 (Steam 오류 페이지 HTML 전체가 찍히지 않게)
	private static String shortMessage(Exception e) {
		if (e instanceof HttpStatusCodeException http) {
			return "HTTP " + http.getStatusCode().value();
		}
		// 연결 오류 메시지에는 요청 주소가 들어가므로 API 키를 가림
		String msg = String.valueOf(e.getMessage()).lines().findFirst().orElse("")
				.replaceAll("key=[^&\\s\"]+", "key=***");
		return msg.length() > 150 ? msg.substring(0, 150) + "..." : msg;
	}

	// 마지막 호출 후 interval 이 지날 때까지 대기
	private void waitInterval(long lastCall, long interval) {
		long wait = lastCall + interval - System.currentTimeMillis();
		if (wait > 0) {
			sleep(wait);
		}
	}

	// 중지 요청이 오면 바로 깨어나도록 0.2초씩 나눠서 대기
	private void sleep(long ms) {
		long end = System.currentTimeMillis() + ms;
		while (!stopRequested && System.currentTimeMillis() < end) {
			try {
				Thread.sleep(Math.min(200, end - System.currentTimeMillis() + 1));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				stopRequested = true;
			}
		}
	}

	private void addLog(String message) {
		String line = LocalDateTime.now().format(TIME) + "  " + message;
		log.info("[수집] {}", message);
		synchronized (logs) {
			logs.addFirst(line);
			while (logs.size() > 30) {
				logs.removeLast();
			}
		}
	}

	public CollectStatus getStatus() {
		// 남은 시간: 상세 1건 ≈ 1.6초, 목록 1페이지 ≈ 61초, 동시접속자 1건 ≈ 0.4초, 리뷰 1게임 ≈ 1.8초 (2회 호출)
		int remaining = Math.max(0, total - processed);
		long perItemMs = phase.contains("목록") ? SPY_ALL_INTERVAL_MS
				: phase.contains("동시접속자") ? WEB_API_INTERVAL_MS + 100
				: phase.contains("리뷰") ? 1_800
				: STORE_INTERVAL_MS;
		long remainingSeconds = running.get() ? remaining * perItemMs / 1000 : 0;

		List<String> logCopy;
		synchronized (logs) {
			logCopy = new ArrayList<>(logs);
		}
		return new CollectStatus(running.get(), running.get() ? phase : "대기", processed, total, errorCount, current,
				startedAt == null ? null : startedAt.format(TIME),
				finishedAt == null ? null : finishedAt.format(TIME),
				remainingSeconds, logCopy);
	}

	@PreDestroy
	public void shutdown() {
		stopRequested = true;
		executor.shutdownNow();
	}
}
