package kr.ac.kopo.gamemarket.game;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TagRepository extends JpaRepository<Tag, Long> {

	Optional<Tag> findByNameAndTagType(String name, TagType tagType);
}
