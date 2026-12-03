package kr.ac.kopo.gamemarket.member;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import kr.ac.kopo.gamemarket.auth.JwtProvider;
import kr.ac.kopo.gamemarket.config.AppProperties;

@Service
public class MemberService {

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtProvider jwtProvider;

	@Autowired
	private AppProperties appProperties;

	/**
	 * 회원가입 - 이메일 중복이면 IllegalArgumentException
	 */
	
	@Transactional
	public Member signup(SignupForm form) {
		String email = normalize(form.getEmail());
		if (memberRepository.existsByEmail(email)) {
			throw new IllegalArgumentException("이미 가입된 이메일입니다.");
		}

		// 비밀번호는 BCrypt로 암호화해서 저장
		Member member = new Member(email, passwordEncoder.encode(form.getPassword()), form.getNickname().trim());

		// application-secret.yml 의 app.admin-emails 에 있는 이메일이면 관리자로 가입
		if (appProperties.isAdminEmail(email)) {
			member.setRole(Role.ADMIN);
		}
		return memberRepository.save(member);
	}

	/**
	 * 로그인 - 성공 시 JWT 반환, 실패 시 null
	 */
	
	@Transactional(readOnly = true)
	public String login(LoginForm form) {
		Member member = memberRepository.findByEmail(normalize(form.getEmail())).orElse(null);
		if (member == null || !passwordEncoder.matches(form.getPassword(), member.getPassword())) {
			return null;
		}
		return issueToken(member);
	}

	/**
	 * 이메일로 회원 조회 (마이 페이지) - 없으면 null
	 */
	@Transactional(readOnly = true)
	public Member findByEmail(String email) {
		return memberRepository.findByEmail(normalize(email)).orElse(null);
	}

	/**
	 * 닉네임 변경 - 토큰에 닉네임이 들어 있으므로 새 토큰을 발급해서 반환
	 * UPDATE 문 없이 setter만 호출하면 트랜잭션 종료 시 JPA가 변경 감지로 UPDATE
	 */
	@Transactional
	public String changeNickname(String email, NicknameForm form) {
		Member member = getMember(email);
		member.setNickname(form.getNickname().trim());
		return issueToken(member);
	}

	/**
	 * 비밀번호 변경 - 현재 비밀번호가 틀리면 IllegalArgumentException
	 * 변경 후에도 로그인 상태가 유지되도록 새 토큰을 발급해서 반환
	 */
	@Transactional
	public String changePassword(String email, PasswordChangeForm form) {
		Member member = getMember(email);
		if (!passwordEncoder.matches(form.getCurrentPassword(), member.getPassword())) {
			throw new IllegalArgumentException("현재 비밀번호가 일치하지 않습니다.");
		}
		if (passwordEncoder.matches(form.getNewPassword(), member.getPassword())) {
			throw new IllegalArgumentException("현재 비밀번호와 다른 비밀번호를 입력하세요.");
		}
		member.setPassword(passwordEncoder.encode(form.getNewPassword()));
		return issueToken(member);
	}

	private Member getMember(String email) {
		return memberRepository.findByEmail(normalize(email))
				.orElseThrow(() -> new IllegalStateException("회원 정보를 찾을 수 없습니다."));
	}

	private String issueToken(Member member) {
		return jwtProvider.createToken(member.getEmail(), member.getNickname(), member.getRole().name());
	}

	// 이메일은 앞뒤 공백 제거 + 소문자로 통일
	private String normalize(String email) {
		return email.trim().toLowerCase();
	}
	
}
