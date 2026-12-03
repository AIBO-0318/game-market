package kr.ac.kopo.gamemarket.interest;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import kr.ac.kopo.gamemarket.member.Member;

public interface InterestKeywordRepository extends JpaRepository<InterestKeyword, Long> {

	List<InterestKeyword> findByMemberOrderByCreatedAtDesc(Member member);

	// 같은 키워드 중복 저장 방지
	boolean existsByMemberAndKeyword(Member member, String keyword);

	// 회원당 저장 개수 제한
	long countByMember(Member member);

	// 삭제 시 본인 것인지 확인 (다른 회원의 id면 빈 값)
	Optional<InterestKeyword> findByIdAndMember(Long id, Member member);
}
