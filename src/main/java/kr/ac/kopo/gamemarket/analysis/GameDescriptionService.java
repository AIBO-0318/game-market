package kr.ac.kopo.gamemarket.analysis;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import kr.ac.kopo.gamemarket.collect.SteamApiClient;
import kr.ac.kopo.gamemarket.game.Game;
import kr.ac.kopo.gamemarket.game.GameRepository;

/**
 * 게임 페이지 설명의 한국어판 (REV-006)
 *
 * 수집할 때는 장르 이름과 출시일을 영어로 맞추려고 스토어 정보를 영어로 받아서 짧은 설명도 영어로 저장됨
 * (영어 설명은 검색의 이름, 설명 일치 가산점에도 쓰므로 그대로 둠)
 * 그래서 게임 페이지를 처음 열 때 Steam에서 한국어 설명을 받아 GM_GAME에 따로 저장하고, 다음부터는 저장한 값을 씀
 *  - Steam은 공식 한국어 설명이 없는 게임이면 영어를 그대로 주므로 한글이 들어 있을 때만 한국어로 저장
 *    (2026-11-24 확인: Palworld, Valheim, Balatro, Timberborn은 한국어, Stardew Valley, Terraria는 영어만)
 *  - 한국어 설명이 없는 게임도 확인 시각을 남겨 다시 부르지 않음
 *  - 받기에 실패하면(인터넷 끊김, Steam 장애) 10분 동안은 다시 부르지 않고 영어 설명을 보여 줌
 *    (없으면 인터넷이 끊긴 동안 게임 페이지를 열 때마다 연결 시간 초과를 기다림)
 */
@Service
public class GameDescriptionService {

	private static final Logger log = LoggerFactory.getLogger(GameDescriptionService.class);

	static final long FAIL_RETRY_MS = 10 * 60_000;
	// GM_GAME.SHORT_DESCRIPTION_KO 길이 (한글은 글자당 3바이트라 4,000바이트 안에 들도록)
	static final int MAX_LENGTH = 1000;

	@Autowired
	private SteamApiClient steamApiClient;

	@Autowired
	private GameRepository gameRepository;

	private volatile long fetchFailedAt;

	/**
	 * 게임 페이지에 보일 설명
	 * @param text   한국어 설명이 있으면 한국어, 없으면 영어 (둘 다 없으면 null)
	 * @param korean text가 한국어 설명인지
	 */
	public record Description(String text, boolean korean) {
	}

	/**
	 * 게임 페이지에 보일 설명 (한국어 설명을 아직 확인하지 않은 게임이면 Steam에서 받아 저장)
	 */
	public Description describe(long appId) {
		Game game = gameRepository.findById(appId).orElse(null);
		if (game == null) {
			return new Description(null, false);
		}
		String ko = game.getShortDescriptionKo();
		if (game.getDescriptionKoCheckedAt() == null && canFetch(System.currentTimeMillis(), fetchFailedAt)) {
			ko = fetch(appId);
		}
		return ko != null ? new Description(ko, true) : new Description(game.getShortDescription(), false);
	}

	// Steam에서 한국어 설명을 받아 저장 (실패하면 null, 10분 동안 쉼)
	private String fetch(long appId) {
		String ko;
		try {
			ko = koreanOrNull(steamApiClient.getShortDescriptionKo(appId));
		} catch (RuntimeException e) {
			fetchFailedAt = System.currentTimeMillis();
			log.warn("한국어 설명 받기 실패 (appid {}), {}분 동안 영어 설명만 사용: {}", appId, FAIL_RETRY_MS / 60_000,
					e.getMessage());
			return null;
		}
		try {
			gameRepository.updateDescriptionKo(appId, ko, LocalDateTime.now());
		} catch (RuntimeException e) {
			// 저장에 실패해도 받은 설명은 그대로 보여 주고, 다음에 열 때 다시 받음
			log.warn("한국어 설명 저장 실패 (appid {}): {}", appId, e.getMessage());
		}
		return ko;
	}

	/**
	 * 받은 설명이 한국어일 때만 저장할 형태로 (HTML 엔티티를 일반 문자로, 앞뒤 공백 제거, 1,000자까지)
	 * 한글이 하나도 없으면 Steam이 대신 준 영어 설명이므로 null
	 */
	static String koreanOrNull(String raw) {
		if (raw == null) {
			return null;
		}
		String text = HtmlUtils.htmlUnescape(raw).strip();
		if (!hasHangul(text)) {
			return null;
		}
		return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
	}

	// 한글 음절(가~힣)이 하나라도 있는지
	static boolean hasHangul(String text) {
		return text.codePoints().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3);
	}

	/**
	 * Steam을 불러도 되는지 (최근 10분 안에 받기에 실패했으면 쉼)
	 * @param failedAt 마지막으로 받기에 실패한 시각 (밀리초, 없으면 0)
	 */
	static boolean canFetch(long nowMillis, long failedAt) {
		return failedAt == 0 || nowMillis - failedAt >= FAIL_RETRY_MS;
	}
}
