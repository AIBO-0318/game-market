package kr.ac.kopo.gamemarket.opportunity;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SteamPairCountRepository extends JpaRepository<SteamPairCount, Long> {

	Optional<SteamPairCount> findByTag1IdAndTag2Id(long tag1Id, long tag2Id);
}
