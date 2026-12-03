package kr.ac.kopo.gamemarket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 게임 소재,장르 시장성 분석 플랫폼 실행 클래스
 * 이클립스: 이 파일 우클릭 > Run As > Java Application (http://localhost:8080)
 * @EnableScheduling: 새벽 자동 수집(CollectScheduler)을 정해진 시각에 실행
 */

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class GameMarketApplication {

	public static void main(String[] args) {
		SpringApplication.run(GameMarketApplication.class, args);
	}
}
