package kr.ac.kopo.gamemarket.game;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * 게임-태그 연결 (GM_GAME_TAG) - 게임 N : M 태그
 * votes(태그 투표수)를 태그 벡터의 가중치로 사용
 */
@Entity
@Table(name = "GM_GAME_TAG", uniqueConstraints = @UniqueConstraint(columnNames = { "app_id", "tag_id" }))
public class GameTag {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "app_id")
	private Game game;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tag_id")
	private Tag tag;

	private Integer votes;

	protected GameTag() {
	}

	GameTag(Game game, Tag tag, Integer votes) {
		this.game = game;
		this.tag = tag;
		this.votes = votes;
	}

	public Long getId() { return id; }
	public Game getGame() { return game; }
	public Tag getTag() { return tag; }
	public Integer getVotes() { return votes; }
}
