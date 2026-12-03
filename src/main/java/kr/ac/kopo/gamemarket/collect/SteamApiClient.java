package kr.ac.kopo.gamemarket.collect;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import kr.ac.kopo.gamemarket.config.SteamProperties;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Steam / SteamSpy 외부 API 호출
 *
 * 호출 제한 주의 (간격 조절은 CollectJob 에서 처리)
 *  - Steam Web API : 하루 10만 회 (동시접속자, 리뷰)
 *  - 스토어 appdetails : 5분에 약 200회 (1.5초에 1회)
 *  - SteamSpy appdetails : 초당 1회
 *  - SteamSpy all : 60초에 1회
 *  - 스토어 검색 : 공식 제한 없음, 화면에 보이는 조합만 0.3초 간격 (간격은 SteamShareService 에서 처리)
 */
@Component
public class SteamApiClient {

	private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

	private final RestClient storeClient;
	private final RestClient steamSpyClient;
	private final RestClient webApiClient;
	// 화면을 보여 주는 중에 부르는 호출용 (응답이 늦으면 화면이 기다리지 않게 타임아웃을 짧게)
	private final RestClient storeQuickClient;
	private final RestClient webApiQuickClient;
	private final SteamProperties props;
	private final JsonMapper jsonMapper;

	public SteamApiClient(SteamProperties props, JsonMapper jsonMapper) {
		this.storeClient = createClient(props.storeUrl());
		this.steamSpyClient = createClient(props.steamspyUrl());
		this.webApiClient = createClient(props.webApiUrl());
		this.storeQuickClient = createClient(props.storeUrl(), 3, 5);
		this.webApiQuickClient = createClient(props.webApiUrl(), 3, 5);
		this.props = props;
		this.jsonMapper = jsonMapper;
	}

	// 응답이 없을 때 수집 작업이 멈추지 않도록 타임아웃 지정
	private RestClient createClient(String baseUrl) {
		return createClient(baseUrl, 10, 60);
	}

	private RestClient createClient(String baseUrl, int connectSeconds, int readSeconds) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(connectSeconds));
		factory.setReadTimeout(Duration.ofSeconds(readSeconds));
		return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
	}

	/**
	 * 게임 상세 (종류, 이름, 장르, 가격, 출시일, 설명 ...)
	 * 없는 appid 이거나 지역 제한 등으로 실패 시 null
	 * l=english: 장르명을 SteamSpy 태그(영문)와 맞추고, 출시일("Feb 26, 2016")을 파싱하기 위해 영문으로 받음
	 */
	@SuppressWarnings("unchecked")
	public Map<String, Object> getAppDetails(long appId) {
		String body = storeClient.get()
				.uri("/api/appdetails?appids={id}&cc=us&l=english", appId)
				.retrieve()
				.body(String.class);

		Map<String, Object> app = (Map<String, Object>) toMap(body).get(String.valueOf(appId));
		if (app == null || !Boolean.TRUE.equals(app.get("success"))) {
			return null;
		}
		return (Map<String, Object>) app.get("data");
	}

	/**
	 * 스토어 짧은 설명 한국어판 (게임 페이지를 보여 주는 중에 부르므로 타임아웃을 짧게)
	 * Steam은 한국어 설명이 없는 게임이면 영어 설명을 그대로 줌 → 한글이 들어 있는지는 부르는 쪽에서 확인
	 * filters=basic: 기본 정보만 받아 응답을 절반으로 줄임
	 * @return 설명 원문 (HTML 엔티티 그대로), 없는 appid 이거나 설명이 없으면 null
	 */
	@SuppressWarnings("unchecked")
	public String getShortDescriptionKo(long appId) {
		String body = storeQuickClient.get()
				.uri("/api/appdetails?appids={id}&cc=us&l=koreana&filters=basic", appId)
				.retrieve()
				.body(String.class);

		Map<String, Object> app = (Map<String, Object>) toMap(body).get(String.valueOf(appId));
		if (app == null || !Boolean.TRUE.equals(app.get("success")) || !(app.get("data") instanceof Map<?, ?> data)) {
			return null;
		}
		return data.get("short_description") instanceof String desc ? desc : null;
	}

	// review_type 값 (새 리뷰 API는 문자열 대신 숫자)
	public static final int REVIEW_POSITIVE = 1;
	public static final int REVIEW_NEGATIVE = 2;

	/**
	 * 리뷰 본문 ("도움이 됨" 순, 기간 제한 없음, 영어)
	 * 항목: recommendationid, review(본문), voted_up, votes_up, timestamp_created, author.playtime_at_review ...
	 * @param reviewType REVIEW_POSITIVE 또는 REVIEW_NEGATIVE
	 */
	@SuppressWarnings("unchecked")
	public List<Map<String, Object>> getReviews(long appId, int reviewType, int count) {
		Map<String, Object> response = getAppReviews(appId, reviewType, count, "english");
		if (response != null && response.get("reviews") instanceof List<?> reviews) {
			return (List<Map<String, Object>>) reviews;
		}
		return List.of();
	}

	/**
	 * Steam Web API IUserReviewsService/GetAppReviews
	 * (예전 store.steampowered.com/appreviews 는 2026-10 말부터 스토어 첫 화면으로 302 리다이렉트되어 사용 불가)
	 * filter=0 도움이 됨 순, day_range=0 기간 제한 없음, purchase_type=1 전체(스팀 구매 + 키 등록)
	 */
	@SuppressWarnings("unchecked")
	private Map<String, Object> getAppReviews(long appId, int reviewType, int count, String language) {
		String body = webApiClient.get()
				.uri(uri -> uri.path("/IUserReviewsService/GetAppReviews/v1/")
						.queryParam("appid", appId)
						.queryParam("num_per_page", count)
						.queryParam("review_type", reviewType)
						.queryParam("filter", 0)
						.queryParam("day_range", 0)
						.queryParam("purchase_type", 1)
						.queryParam("languages[0]", language)
						.build())
				.retrieve()
				.body(String.class);

		return toMap(body).get("response") instanceof Map<?, ?> response ? (Map<String, Object>) response : null;
	}

	/**
	 * SteamSpy 상세 (tags: 태그별 투표수, owners: 추정 보유자 범위 ...)
	 */
	public Map<String, Object> getSteamSpyDetails(long appId) {
		String body = steamSpyClient.get()
				.uri("?request=appdetails&appid={id}", appId)
				.retrieve()
				.body(String.class);

		return toMap(body);
	}

	/**
	 * SteamSpy 전체 목록 한 페이지 (1000개, 보유자 수 많은 순)
	 * 결과: { "appid": {appid, name, developer, publisher, owners, positive, negative, initialprice ...}, ... }
	 */
	public Map<String, Object> getSteamSpyAll(int page) {
		String body = steamSpyClient.get()
				.uri("?request=all&page={page}", page)
				.retrieve()
				.body(String.class);

		return toMap(body);
	}

	/**
	 * 현재 동시접속자 수 (Steam Web API ISteamUserStats/GetNumberOfCurrentPlayers)
	 * 응답: {"response":{"player_count":5578,"result":1}}
	 * 데이터가 없는 게임은 404 + {"response":{"result":42}} 로 오므로 null
	 */
	@SuppressWarnings("unchecked")
	public Integer getCurrentPlayers(long appId) {
		String body;
		try {
			body = webApiClient.get()
					.uri(uri -> {
						uri.path("/ISteamUserStats/GetNumberOfCurrentPlayers/v1/").queryParam("appid", appId);
						if (props.hasApiKey()) {
							uri.queryParam("key", props.apiKey());
						}
						return uri.build();
					})
					.retrieve()
					.body(String.class);
		} catch (HttpClientErrorException.NotFound e) {
			return null;
		}

		if (!(toMap(body).get("response") instanceof Map<?, ?> response)
				|| !Integer.valueOf(1).equals(SteamParser.toInt(response.get("result")))) {
			return null;
		}
		return SteamParser.toInt(((Map<String, Object>) response).get("player_count"));
	}

	/**
	 * Steam 태그 전체 목록 (IStoreService/GetTagList, 키 불필요) - 스토어 검색에 쓸 태그 번호
	 * 응답: {"response":{"version_hash":"...","tags":[{"tagid":9,"name":"Strategy"}, ...]}}
	 * @return 태그 이름(영문) → Steam 태그 번호
	 */
	public Map<String, Integer> getStoreTagIds() {
		String body = webApiQuickClient.get()
				.uri("/IStoreService/GetTagList/v1/?language=english")
				.retrieve()
				.body(String.class);

		Map<String, Integer> result = new HashMap<>();
		if (toMap(body).get("response") instanceof Map<?, ?> response && response.get("tags") instanceof List<?> tags) {
			for (Object o : tags) {
				if (o instanceof Map<?, ?> tag && tag.get("name") instanceof String name) {
					Integer id = SteamParser.toInt(tag.get("tagid"));
					if (id != null) {
						result.put(name, id);
					}
				}
			}
		}
		return result;
	}

	/**
	 * Steam 스토어 검색으로 태그가 모두 붙은 게임 수 (OPP-005, 공식 문서가 없는 스토어 검색 화면용 주소라 화면에 보이는 조합만 조금씩 부름)
	 * category1=998 게임만 (DLC, 사운드트랙 제외, 출시 예정 게임은 포함될 수 있음), count=1 목록은 1개만 받고 total_count만 씀
	 * @param steamTagIds Steam 태그 번호 (비우면 Steam 전체 게임 수)
	 */
	public Integer countStoreGames(List<Integer> steamTagIds) {
		String body = storeQuickClient.get()
				.uri(uri -> {
					uri.path("/search/results/").queryParam("query", "").queryParam("start", 0).queryParam("count", 1)
							.queryParam("category1", 998).queryParam("infinite", 1)
							.queryParam("cc", "us").queryParam("l", "english");
					if (!steamTagIds.isEmpty()) {
						uri.queryParam("tags", String.join(",", steamTagIds.stream().map(String::valueOf).toList()));
					}
					return uri.build();
				})
				.retrieve()
				.body(String.class);

		return SteamParser.toInt(toMap(body).get("total_count"));
	}

	// SteamSpy는 Content-Type이 JSON이 아닐 때가 있어 문자열로 받아 직접 변환
	// 서버 장애 때는 200으로 "Connection failed ..." 같은 문장을 주므로 JSON이 아니면 따로 알림 (CollectJob이 재시도)
	private Map<String, Object> toMap(String json) {
		String body = json == null ? "" : json.strip();
		if (!body.startsWith("{")) {
			String head = body.length() > 80 ? body.substring(0, 80) + "..." : body;
			throw new SteamResponseException("JSON이 아닌 응답: " + (head.isEmpty() ? "(빈 응답)" : head));
		}
		return jsonMapper.readValue(body, MAP_TYPE);
	}
}
