package kr.ac.kopo.gamemarket.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application-secret.yml 의 app.* 설정값
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
		List<String> adminEmails  // 관리자 권한을 줄 이메일 목록
) {

	public boolean isAdminEmail(String email) {
		return adminEmails != null && email != null
				&& adminEmails.stream().anyMatch(a -> a.trim().equalsIgnoreCase(email.trim()));
	}
}
