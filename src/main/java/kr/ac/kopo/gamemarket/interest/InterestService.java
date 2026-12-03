package kr.ac.kopo.gamemarket.interest;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.ac.kopo.gamemarket.member.Member;
import kr.ac.kopo.gamemarket.member.MemberRepository;

/**
 * 관심 소재, 조회 이력 (마이 페이지)
 * 실패하면 IllegalArgumentException (메시지를 그대로 화면에 표시)
 */
@Service
public class InterestService {

	// 회원당 저장할 수 있는 관심 소재 수
	public static final int MAX_INTERESTS = 20;

	@Autowired
	private InterestKeywordRepository interestKeywordRepository;

	@Autowired
	private SearchHistoryRepository searchHistoryRepository;

	@Autowired
	private MemberRepository memberRepository;

	@Transactional(readOnly = true)
	public List<InterestKeyword> getInterests(String email) {
		return interestKeywordRepository.findByMemberOrderByCreatedAtDesc(getMember(email));
	}

	// 최근 조회 이력 20개
	@Transactional(readOnly = true)
	public List<SearchHistory> getRecentHistories(String email) {
		return searchHistoryRepository.findTop20ByMemberOrderBySearchedAtDesc(getMember(email));
	}

	// 검색할 때마다 조회 이력 저장
	@Transactional
	public void addHistory(String email, String keyword, int resultCount) {
		String k = keyword.length() > 200 ? keyword.substring(0, 200) : keyword;
		searchHistoryRepository.save(new SearchHistory(getMember(email), k, resultCount));
	}

	@Transactional
	public void addInterest(String email, String rawKeyword) {
		Member member = getMember(email);

		// 앞뒤 공백 제거, 중간 공백 여러 개는 하나로
		String keyword = rawKeyword.trim().replaceAll("\\s+", " ");

		if (interestKeywordRepository.existsByMemberAndKeyword(member, keyword)) {
			throw new IllegalArgumentException("이미 저장한 관심 소재입니다.");
		}
		if (interestKeywordRepository.countByMember(member) >= MAX_INTERESTS) {
			throw new IllegalArgumentException("관심 소재는 " + MAX_INTERESTS + "개까지 저장할 수 있습니다.");
		}
		interestKeywordRepository.save(new InterestKeyword(member, keyword));
	}

	@Transactional
	public void deleteInterest(String email, Long id) {
		// 본인 것만 삭제 (다른 회원의 id를 보내면 찾을 수 없음)
		InterestKeyword interest = interestKeywordRepository.findByIdAndMember(id, getMember(email))
				.orElseThrow(() -> new IllegalArgumentException("삭제할 수 없는 관심 소재입니다."));
		interestKeywordRepository.delete(interest);
	}

	private Member getMember(String email) {
		return memberRepository.findByEmail(email)
				.orElseThrow(() -> new IllegalStateException("회원 정보를 찾을 수 없습니다."));
	}
}
