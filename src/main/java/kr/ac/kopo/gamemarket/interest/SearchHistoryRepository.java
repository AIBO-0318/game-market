package kr.ac.kopo.gamemarket.interest;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import kr.ac.kopo.gamemarket.member.Member;

public interface SearchHistoryRepository extends JpaRepository<SearchHistory, Long> {

	List<SearchHistory> findTop20ByMemberOrderBySearchedAtDesc(Member member);
	
}
