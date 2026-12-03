package kr.ac.kopo.gamemarket.collect;

/**
 * 외부 API가 HTTP 200으로 JSON이 아닌 응답을 준 경우
 * (예: SteamSpy가 서버 장애 때 "Connection failed ..." 같은 오류 문장을 그대로 돌려줌)
 * 일시적인 문제일 때가 많아 CollectJob에서 잠시 기다렸다가 다시 시도함
 */
public class SteamResponseException extends RuntimeException {

	public SteamResponseException(String message) {
		super(message);
	}
}
