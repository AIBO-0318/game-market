package kr.ac.kopo.gamemarket.member;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import kr.ac.kopo.gamemarket.config.AppProperties;

/**
 * 서버 시작 시 app.admin-emails 에 적힌 기존 회원을 관리자로 변경 (JPA 변경 감지로 UPDATE)
 * 아직 가입 전인 이메일은 가입할 때 MemberService 에서 관리자로 생성됨
 */

@Component
public class AdminInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

	@Autowired
	private AppProperties appProperties;

	@Autowired
	private MemberRepository memberRepository;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (appProperties.adminEmails() == null) {
			return;
		}
		for (String email : appProperties.adminEmails()) {
			Member member = memberRepository.findByEmail(email.trim().toLowerCase()).orElse(null);
			if (member != null && member.getRole() != Role.ADMIN) {
				member.setRole(Role.ADMIN);
				log.info("관리자 권한 부여: {}", member.getEmail());
			}
		}
	}
}
