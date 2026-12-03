package kr.ac.kopo.gamemarket.member;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import kr.ac.kopo.gamemarket.interest.InterestKeyword;

/**
 * 회원 (GM_MEMBER)
 */
@Entity
@Table(name = "GM_MEMBER")
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 100)
	private String email;

	// BCrypt 암호화된 비밀번호
	@Column(nullable = false, length = 100)
	private String password;

	@Column(nullable = false, length = 50)
	private String nickname;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Role role = Role.USER;

	@Column(nullable = false)
	private LocalDateTime createdAt = LocalDateTime.now();

	// 회원 1 : N 관심 소재
	@OneToMany(mappedBy = "member")
	private List<InterestKeyword> interests = new ArrayList<>();

	protected Member() {
	}

	public Member(String email, String password, String nickname) {
		this.email = email;
		this.password = password;
		this.nickname = nickname;
	}

	public Long getId() { return id; }
	public String getEmail() { return email; }
	public String getPassword() { return password; }
	public String getNickname() { return nickname; }
	public Role getRole() { return role; }
	public LocalDateTime getCreatedAt() { return createdAt; }
	public List<InterestKeyword> getInterests() { return interests; }

	public void setNickname(String nickname) { this.nickname = nickname; }
	public void setPassword(String password) { this.password = password; }
	public void setRole(Role role) { this.role = role; }
	
}
