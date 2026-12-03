package kr.ac.kopo.gamemarket.game;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * 태그/장르 (GM_TAG) - 키워드 매칭과 태그 벡터의 기준
 */
@Entity
@Table(name = "GM_TAG", uniqueConstraints = @UniqueConstraint(columnNames = { "name", "tag_type" }))
public class Tag {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "tag_type", nullable = false, length = 10)
	private TagType tagType;

	protected Tag() {
	}

	public Tag(String name, TagType tagType) {
		this.name = name;
		this.tagType = tagType;
	}

	public Long getId() { return id; }
	public String getName() { return name; }
	public TagType getTagType() { return tagType; }
}
