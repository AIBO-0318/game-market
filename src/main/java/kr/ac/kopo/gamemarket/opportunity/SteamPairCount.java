package kr.ac.kopo.gamemarket.opportunity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * 태그 조합의 Steam 전체 게임 수 (GM_STEAM_PAIR_COUNT) - OPP-005
 * Steam 스토어 검색으로 받은 값을 30일 동안 다시 쓰려고 저장 (화면에 보인 조합만, 오래되면 다음에 보일 때 다시 받음)
 *
 * tag1_id, tag2_id는 GM_TAG의 id (tag1 < tag2), Steam 전체 게임 수는 0, 0 행
 * 수집 데이터가 아니라 화면용 캐시라 GM_TAG와 외래키로 묶지 않음 (0, 0 행도 있어서)
 */
@Entity
@Table(name = "GM_STEAM_PAIR_COUNT", uniqueConstraints = @UniqueConstraint(columnNames = { "tag1_id", "tag2_id" }))
public class SteamPairCount {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "tag1_id", nullable = false)
	private long tag1Id;

	@Column(name = "tag2_id", nullable = false)
	private long tag2Id;

	// 두 태그가 모두 붙은 Steam 게임 수 (출시 예정 게임 포함될 수 있음)
	@Column(nullable = false)
	private int steamGames;

	// Steam에서 받은 시각
	@Column(nullable = false)
	private LocalDateTime checkedAt;

	protected SteamPairCount() {
	}

	public SteamPairCount(long tag1Id, long tag2Id, int steamGames, LocalDateTime checkedAt) {
		this.tag1Id = tag1Id;
		this.tag2Id = tag2Id;
		this.steamGames = steamGames;
		this.checkedAt = checkedAt;
	}

	// 다시 받은 값으로 갱신
	public void update(int steamGames, LocalDateTime checkedAt) {
		this.steamGames = steamGames;
		this.checkedAt = checkedAt;
	}

	public Long getId() { return id; }
	public long getTag1Id() { return tag1Id; }
	public long getTag2Id() { return tag2Id; }
	public int getSteamGames() { return steamGames; }
	public LocalDateTime getCheckedAt() { return checkedAt; }
}
