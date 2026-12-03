package kr.ac.kopo.gamemarket.collect;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 자동 수집 실행 기록 (GM_COLLECT_RUN) - COL-007
 * 새벽 자동 수집, "지금 자동 수집 실행" 버튼이 끝날 때마다 한 줄 저장
 * (예전에는 메모리에만 두어 앱을 다시 켜면 마지막 결과가 사라졌음)
 */
@Entity
@Table(name = "GM_COLLECT_RUN")
public class CollectRun {

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private LocalDateTime startedAt;

	private LocalDateTime finishedAt;

	// 완료, 중지됨, 실패, 건너뜀
	@Column(nullable = false, length = 20)
	private String status;

	// "완료 (목록 10페이지, 새 게임 상세 12개, ...)" 처럼 관리자 화면에 보이는 결과
	@Column(nullable = false, length = 1000)
	private String result;

	// true: 관리자가 버튼으로 실행, false: 새벽 자동 실행
	@Column(nullable = false)
	private boolean byButton;

	protected CollectRun() {
	}

	public CollectRun(LocalDateTime startedAt, LocalDateTime finishedAt, String status, String result, boolean byButton) {
		this.startedAt = startedAt;
		this.finishedAt = finishedAt;
		this.status = status;
		this.result = result.length() > 1000 ? result.substring(0, 1000) : result;
		this.byButton = byButton;
	}

	/**
	 * 결과 문구 뒤에 덧붙임 (아침 목록 갱신 다시 시도 결과, 1000자를 넘으면 자름)
	 */
	public void appendResult(String note) {
		String next = result + note;
		result = next.length() > 1000 ? next.substring(0, 1000) : next;
	}

	/**
	 * 관리자 화면 표시: "11-17 03:00:00 ~ 11-17 03:58:12  완료 (...)  (버튼으로 실행)"
	 */
	public String toText() {
		String time = finishedAt == null || finishedAt.equals(startedAt) ? startedAt.format(TIME)
				: startedAt.format(TIME) + " ~ " + finishedAt.format(TIME);
		return time + "  " + result + (byButton ? "  (버튼으로 실행)" : "");
	}

	public Long getId() { return id; }
	public LocalDateTime getStartedAt() { return startedAt; }
	public LocalDateTime getFinishedAt() { return finishedAt; }
	public String getStatus() { return status; }
	public String getResult() { return result; }
	public boolean isByButton() { return byButton; }
}
