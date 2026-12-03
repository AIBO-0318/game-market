package kr.ac.kopo.gamemarket.collect;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import kr.ac.kopo.gamemarket.config.CollectProperties;

/**
 * 새벽 자동 수집 (application.yml 의 collect.auto.cron, 기본 매일 03:00)
 * 관리자가 버튼을 누르지 않아도 데이터를 최신으로 유지 - 앱이 켜져 있을 때만 실행됨
 * 목록 갱신만 실패한 날은 아침(collect.auto.seed-retry-cron, 기본 07:30)에 목록 갱신을 다시 시도
 */
@Component
public class CollectScheduler {

	private static final Logger log = LoggerFactory.getLogger(CollectScheduler.class);
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	@Autowired
	private CollectJob collectJob;

	@Autowired
	private CollectProperties props;

	@Scheduled(cron = "${collect.auto.cron}")
	public void runDaily() {
		if (!props.auto().enabled()) {
			return;
		}
		log.info("[자동 수집] 시작");
		collectJob.startAuto(props.auto().seedPages(), props.auto().refreshDays(), false);
	}

	/**
	 * 아침 목록 갱신 다시 시도 (collect.auto.seed-retry-cron, 기본 매일 07:30)
	 * 새벽 자동 수집에서 목록 갱신만 실패한 날에만 실행 (SteamSpy가 새벽 3~5시에 자주 과부하)
	 */
	@Scheduled(cron = "${collect.auto.seed-retry-cron}")
	public void retrySeed() {
		if (!props.auto().enabled()) {
			return;
		}
		if (collectJob.startSeedRetry(props.auto().seedPages())) {
			log.info("[자동 수집] 목록 갱신 다시 시도 시작");
		}
	}

	/**
	 * "지금 자동 수집 실행" 버튼 - 새벽과 같은 순서를 지금 바로 실행 (다른 수집이 실행 중이면 false)
	 */
	public boolean runNow() {
		return collectJob.startAuto(props.auto().seedPages(), props.auto().refreshDays(), true);
	}

	/**
	 * 다음 자동 수집 시각 (관리자 화면 표시)
	 */
	public String nextRun() {
		if (!props.auto().enabled()) {
			return "사용 안 함";
		}
		LocalDateTime next = CronExpression.parse(props.auto().cron()).next(LocalDateTime.now());
		return next == null ? "-" : next.format(TIME);
	}
}
