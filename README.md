# 게임 소재, 장르 시장성 분석 플랫폼

인공지능 프로그래밍 실습 프로젝트 1 (김재현)

최종 보고서 (발표 피드백과 향후 계획): [PDF](문서/최종보고서.pdf), [워드](문서/최종보고서.docx)

기말 발표 자료 (11장): [PDF](문서/기말발표.pdf), [발표 노트](문서/발표노트.pdf)

간트 차트: [PDF](문서/간트차트.pdf), [엑셀](문서/간트차트.xlsx)

요구사항명세서: [PDF](문서/요구사항명세서.pdf), [엑셀](문서/요구사항명세서.xlsx)

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어/빌드 | Java 17, Maven (jar, 내장 톰캣) |
| 프레임워크 | Spring Boot 4.1.1 |
| DB | Oracle XE 21c (`c##hr`), Spring Data JPA (Hibernate) |
| 인증 | Spring Security + JWT (jjwt 0.13, 쿠키 `ACCESS_TOKEN` 또는 `Authorization: Bearer`) |
| 화면 | Thymeleaf + Chart.js 4.6.1 (static/js에 포함, 인터넷 없이 동작) |
| 외부 API | Steam 스토어 API, Steam Web API, SteamSpy |

## 실행 방법 (이클립스)

1. 이클립스 실행 → `AI-Programming` 우클릭 → **Maven > Update Project** (Alt+F5)
   - 기존 Dynamic Web 프로젝트에서 Boot(jar)로 바뀌었으므로 처음 한 번 꼭 실행
2. `GameMarketApplication.java` 우클릭 → **Run As > Java Application**
   - Tomcat 서버(Servers 탭)에 추가하지 않음. 내장 톰캣이 8080 포트로 뜸
   - Servers 탭의 Tomcat이 켜져 있으면 8080 충돌 → 먼저 끌 것
3. http://localhost:8080 접속 → 대시보드에서 키워드 검색 (데이터가 없으면 관리자가 수집 관리에서 먼저 수집)

## 회원가입 / 로그인

| 주소 | 설명 |
|---|---|
| `GET/POST /signup` | 회원가입 (이메일 중복, 형식, 비밀번호 8~20자, 확인 일치, 닉네임 2~20자 검증) |
| `GET/POST /login` | 로그인 → JWT를 `ACCESS_TOKEN` 쿠키(HttpOnly, SameSite=Lax, 24시간)로 발급 |
| `POST /logout` | 쿠키 삭제 후 메인으로 |
| `POST /api/auth/login` | JSON 로그인 → `{"tokenType":"Bearer","accessToken":"...","expiresIn":86400}` (초, 24시간) |
| `GET /api/me` | `Authorization: Bearer {토큰}` 헤더로 내 정보 조회 (JWT 시연용) |

- 비밀번호는 BCrypt로 암호화해 저장, 이메일은 소문자로 통일
- 로그인이 필요한 화면에 비로그인으로 접근하면 `/login?redirect=원래주소` 로 이동, 로그인 후 원래 화면으로 복귀 (API는 401)
- 컨트롤러에서 로그인 회원 꺼내기: `@AuthenticationPrincipal LoginMember loginMember` (비로그인이면 null)
- 모든 화면에서 `${loginMember}` 사용 가능 (`LoginMemberAdvice`), 상단 메뉴는 `fragments/header.html`

Postman 시연 예시

```
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{"email": "user@test.com", "password": "password1"}
```

응답의 `accessToken` 을 `GET http://localhost:8080/api/me` 의 Authorization 탭 → Bearer Token 에 넣어 호출

## 시장성 분석 (개요서 3, 4, 5번)

| 주소 | 기능 |
|---|---|
| `GET /` | 대시보드: 검색창, 기회 조합 Top 10, 태그별 시장 규모(상위 15), 연도별 출시 수, 가격대 분포, 보유자 상위 게임 |
| `GET /search?q=키워드` | 유사 게임 검색 + 시장성 리포트 + 플레이어 니즈 + 블루오션 조합 추천 (로그인 시 조회 이력 저장) |
| `GET /games/{appId}` | 게임 페이지: 게임 정보 + 그 게임 리뷰 100개 분석 |
| `POST /search/save` | 검색 키워드를 관심 소재로 저장 (로그인 필요) |

**3. 유사 게임 검색** (`TagMatcher`, `MarketAnalysisService.search`)
1. 키워드 → Steam 태그 매칭: 영어는 태그 이름과 비교(복수형, 앞부분 포함), 한글은 사전으로 영어 태그로 변환 ("좀비 생존" → Zombies, Survival). 쉼표로 여러 소재 입력 가능
   - 태그 한글 이름: `resources/tag-ko.tsv` (영어 TAB 한글, 약 450개). 화면의 태그는 "블랙 코미디 (Dark Humor)"처럼 같이 표시하고, 한글 이름 그대로 검색해도 그 태그를 찾음. RPG, FPS처럼 영어로 쓰는 태그는 넣지 않음
   - 한글 검색은 사전 키워드(`TagMatcher.KOREAN`, 줄임말 포함: 시뮬, 소울류, 뱀서, 타이쿤 등)와 태그 한글 이름을 함께 쓰고, 긴 말부터 찾음 ("도시 건설" → City Builder만, "블랙 코미디 좀비" → Dark Humor, Zombies)
2. 게임마다 태그 벡터 `{태그: 가중치}` (가중치 = 투표수 / 그 게임 최대 투표수, 장르는 0.5)
3. 매칭된 태그를 **소재 묶음**으로 나눔 (`TagMatcher.groups`, 같은 말에서 나온 같은 뜻 태그끼리): "농장 경영" → [Farming Sim, Farming, Agriculture], [Management, Economy]
   - 영어 구절은 구절 전체가 태그 이름과 똑같을 때만 한 묶음, 더 긴 태그 이름의 일부이면 단어마다 묶음: "open world survival" → [Open World Survival Craft], [Open World], [Survival] (2026-11-18 전에는 한 묶음이라 1,558개, 지금 170개)
4. **소재 묶음 일치도** (`matchScore`) = 묶음마다 그 묶음 태그 중 가장 높은 가중치를, 묶음 IDF(ln(전체 게임 수 / 그 묶음 태그가 붙은 게임 수))로 가중 평균 (0~1). 드문 소재(농장)가 흔한 소재(경영)보다 무거워서 경영 태그만 맞는 게임은 걸러짐
5. 게임 이름에 키워드가 있으면 +0.5, 설명에 있으면 +0.15
6. 0.5 이상인 게임을 유사도 순으로 정렬 (매칭된 태그가 없으면 이름, 설명 가산점 0.1 이상)
   - 2026-11-18 변경 전에는 매칭 태그를 같은 무게로 본 코사인 유사도 0.1 이상이라, "농장 경영" 572개 중 농장 게임이 99개뿐이었음 (변경 후 102개 중 97%)

**3-1. 게임 이름으로 분석** (`GameMatcher`, `MarketAnalysisService.searchByGame`)
- 검색어가 게임 이름과 같으면(띄어쓰기, 대소문자, 기호 무시) 그 게임 기준 분석: "Stardew Valley", "slay the spire"
- 기준 게임의 대표 태그 10개(가중치 그대로)를 검색 벡터로 → 코사인 유사도 0.2 이상 중 상위 100개로 리포트
- Steam은 한글 게임 이름을 주지 않아서 인기 게임 약 80개는 한글 이름, 줄임말 사전(`GameMatcher.ALIAS`): "메이플스토리", "배그", "스타듀밸리"
- 검색어가 태그 이름과 똑같거나 쉼표가 있으면 키워드 검색. 이름 일부("stardew")는 "게임 이름으로 분석하기" 후보 링크로 안내

**4. 시장성 리포트** (`MarketAnalysisService.buildReport`)
- 추정 보유자 중앙값/합계, 유료 게임 중앙 가격, 게임당 추정 매출 중앙값, 추정 매출 합계 범위(보유자 범위 x 정가), 평균 긍정 평가율
- 현재 동시접속자 합계와 중앙값 (Steam Web API, 데이터가 있는 게임 기준) → 지금도 플레이되는 시장인지 판단. 유사 게임 표에도 "현재 동시접속자" 열 표시
- 유사 게임 표, 대시보드 상위 게임 표는 게임 이름 아래에 [리뷰 분석](`/games/{appId}`) [Steam 상점](새 탭) 버튼 (`fragments/game-links.html`)
- 연도별 출시 추이(출시 수 + 보유자 중앙값), 가격대별 게임 수와 보유자(게임 수 + 게임 1개당 보유자 중앙값), 함께 많이 쓰인 태그 상위 10
  - 최근 2년(올해, 작년)은 아직 보유자 5만 이상으로 올라오지 않은 신작이 많아 적게 잡히므로 연한 막대와 툴팁 "(집계 중)"으로 구분 (`INCOMPLETE_YEARS`, 대시보드 차트도 같음)
- 경쟁 강도: 최근 3년 출시 비중 35% 이상, 상위 10% 게임의 보유자 비중 60% 이상, 유사 게임 150개 이상 중 해당 개수로 낮음/보통/높음 (10개 미만은 판단 어려움). 위와 같은 이유로 신작 비중이 낮게 나올 수 있다는 주의 문장을 함께 표시

**5. 대시보드** (`MarketAnalysisService.dashboard`, `static/js/charts.js`)
- Chart.js 막대+선 혼합 차트, 가로 막대 차트. 데이터는 서버에서 JSON으로 만들어 화면에 전달
- 연도별 출시, 판매 추이: 출시 수(막대) + 출시 연도별 추정 보유자 합계(선, 판매량 대신 쓰는 SteamSpy 추정치)

분석 데이터는 `GameDataCache`가 메모리에 두고, 수집으로 게임/태그 수가 바뀌거나 수집 작업이 끝나면 다음 요청 때 다시 읽음.
주의: 수집 대상이 SteamSpy 보유자 상위 게임이라 성공작 위주로 집계됨, 매출은 할인, 환불, 지역 가격, 수수료 미반영 단순 추정.

## 마이 페이지 (`/my`, 로그인 필요)

상단 메뉴의 "닉네임님"을 누르면 이동

| 주소 | 기능 |
|---|---|
| `GET /my` | 내 정보(이메일, 닉네임, 권한, 가입일), 관심 소재, 최근 조회 이력 20개 |
| `POST /my/nickname` | 닉네임 변경 (토큰에 닉네임이 들어 있어 새 토큰을 재발급, 상단 메뉴에 바로 반영) |
| `POST /my/password` | 비밀번호 변경 (현재 비밀번호 확인, 같은 비밀번호 불가, 변경 후에도 로그인 유지) |
| `POST /my/interests` | 관심 소재 추가 (중복 불가, 회원당 20개까지) |
| `POST /my/interests/{id}/delete` | 관심 소재 삭제 (본인 것만, `findByIdAndMember` 로 확인) |

- 수정은 UPDATE 문 없이 엔티티 setter만 호출 → 트랜잭션 종료 시 JPA 변경 감지로 반영
- 처리 후 `/my#영역` 으로 돌아가고 결과 메시지는 flash 로 한 번만 표시
- 조회 이력은 로그인한 상태로 검색(`/search`)할 때마다 저장

## Steam 데이터 수집 (관리자)

`/admin/collect` (상단 메뉴 "수집 관리") - **ADMIN 권한 필요**

관리자 만들기 (SQL 불필요, JPA가 처리): `application-secret.yml` 의 `app.admin-emails` 에 이메일 등록

```yaml
app:
  admin-emails:
    - 내이메일@example.com
```

- 그 이메일로 **회원가입하면 관리자로 가입**됨 (`MemberService.signup`)
- 이미 일반 회원으로 가입했다면 **서버 재시작 시 관리자로 변경**됨 (`AdminInitializer`) → 로그아웃 후 다시 로그인 (권한이 토큰에 담기므로)

| 단계 | 내용 | 걸리는 시간 |
|---|---|---|
| 1단계 목록 수집 | SteamSpy `request=all` 페이지(1,000개, 보유자 많은 순) → 이름, 개발사, 추정 보유자, 리뷰 수, 가격. 새 게임은 보유자 5만 이상만 추가, 이미 받은 범위에서 처음 보는 게임이 절반을 넘는 페이지는 응답 이상으로 보고 그 페이지만 건너뜀 (재시도해도 실패한 페이지도 건너뛰고, 연속 2페이지 실패 시 중단) | 페이지당 약 1초 + 페이지 사이 60초 대기 |
| 2단계 상세 수집 | 게임마다 SteamSpy 상세(태그, 투표수) + 스토어 상세(종류, 출시일, 장르, 설명, 정가) + 현재 동시접속자 | 게임당 약 1.7초 (1,000개 ≈ 30분) |
| 동시접속자 갱신 | 분석 대상 게임마다 Steam Web API `GetNumberOfCurrentPlayers` → 현재 동시접속자 수, 확인 시각 | 게임당 약 0.6초 (1만 개 ≈ 1시간 40분) |
| 리뷰 수집 | 분석 대상 게임마다 Steam Web API `IUserReviewsService/GetAppReviews` → "도움이 됨" 순 추천 50개, 비추천 50개 (영어). 아직 안 받은 게임만 | 게임당 약 1.3초 (5,000개 ≈ 1시간 50분) |
| 태그 조합 통계 갱신 | API 호출 없음. 분석 대상 게임의 주요 소재 태그(가중치 0.5 이상, 장르와 일반 태그 제외) 두 개 조합마다 게임 수, 보유자 중앙값, 리뷰 수 중앙값, 최근 3년 출시 비중 → `GM_TAG_PAIR_STAT` (게임 5개 미만 조합 제외, 전부 지우고 다시 저장). 같이 기회 점수(OPP-002) = 수요 백분위(보유자, 리뷰 수 중앙값) - 공급 백분위(게임 수), 한 회사 게임이 40% 이상이면 시리즈 쏠림으로 추천, 순위에서 제외 | 약 1초 (조합 1만 2천여 개) |

**새벽 자동 수집** (`CollectScheduler`, 매일 03:00): 버튼을 누르지 않아도 목록 갱신(10페이지, 보유자 상위 1만 개) → 새 게임 상세 수집 → 30일 지난 상세 재수집 → 리뷰 수집(새 게임, 30일 지난 게임) → 동시접속자 갱신 → 태그 조합 통계 갱신(OPP-001)을 차례로 실행

```yaml
collect:
  auto:
    enabled: true                     # false 로 끄기
    cron: "0 0 3 * * *"               # 초 분 시 일 월 요일
    seed-retry-cron: "0 30 7 * * *"   # 목록 갱신만 실패한 날 다시 시도할 시각
    seed-pages: 10
    refresh-days: 30
```

- 앱이 켜져 있을 때만 실행됨 (꺼져 있던 날은 건너뜀). 수동 수집이 실행 중이면 그날은 건너뜀
- 한 단계가 실패해도 다음 단계는 계속 진행. 목록 갱신이 실패하면(SteamSpy 장애) 기존 목록으로 나머지 단계를 진행하고 실패 이유를 기록에 남김
- **아침 목록 갱신 다시 시도** (`CollectJob.startSeedRetry`, 매일 07:30): 새벽에 목록 갱신만 실패한 날에만 목록 갱신과 태그 조합 통계를 다시 실행하고, 결과를 그날 새벽 기록 뒤에 " / 07:30 목록 갱신 다시 시도 성공 (...)"처럼 덧붙임. 새로 들어온 게임의 상세는 다음 새벽에 받음
  - SteamSpy는 새벽 3~5시에 "Too many connections"로 계속 거절함 (2026-11-17부터 이레 연속, 같은 날 오전에는 정상). 처음에는 같은 실행 안에서 1시간 반 뒤에 다시 시도했지만 여전히 그 시간대라 한 번도 성공하지 못해서 아침으로 옮김
- 관리자 화면에 다음 실행 시각, 마지막 자동 수집 결과, 최근 7회 기록 표시. 결과는 끝날 때마다 `GM_COLLECT_RUN`에 저장되어 서버를 다시 켜도 남음 (건너뛴 날도 기록)
- 수동 버튼은 그대로 사용 가능. **지금 자동 수집 실행** 버튼은 같은 순서를 바로 한 번에 실행 (`POST /admin/collect/auto`)

- 백그라운드에서 실행되며 화면은 2초마다 진행률, 남은 시간, 로그를 갱신
- **중지** 버튼 → 현재 게임까지 처리 후 멈춤. 상세 수집은 완료된 게임을 건너뛰므로 다시 시작하면 이어서 진행
- 요청 제한(429/403)이면 60초, Steam 서버 일시 오류(5xx)면 10초, HTTP 200인데 JSON이 아닌 응답(SteamSpy의 "Connection failed" 같은 오류 문장)이면 60초 기다렸다가 최대 2번 재시도
- 서버를 끄거나 devtools가 재시작하면 작업도 멈춤 → 다시 시작하면 이어서 진행
- `GM_GAME.APP_TYPE` 이 `game` 인 것만 분석 대상 (dlc, demo 등은 제외)
- `GM_GAME.COLLECTED_AT` 이 null 이면 목록만 수집된 상태
- `GM_GAME.REVIEWS_COLLECTED_AT` 이 null 이면 리뷰를 아직 안 받은 게임. 리뷰를 다시 받으면 그 게임의 기존 리뷰를 지우고 새로 저장
- 리뷰 본문은 Steam 서식 태그(`[b]`, `[h1]` 등)를 지우고 4000바이트까지만 저장. 작성자(steamid)는 저장하지 않음
- 예전 스토어 리뷰 주소 `store.steampowered.com/appreviews/{id}?json=1` 은 2026년 10월 말부터 스토어 첫 화면으로 302 리다이렉트되어 사용 불가 → Web API `GetAppReviews` 로 교체 (숫자 파라미터: `review_type` 1 추천 / 2 비추천, `filter` 0 도움이 됨 순, `languages[0]=english`)
- 리뷰 키워드(REV-002): 추천, 비추천 리뷰 각각에서 TF(그 그룹 리뷰 중 나온 비율) x IDF(전체 리뷰 1/8 표본에서 드문 정도)로 점수를 매기고, 반대 그룹보다 1.5배 이상 자주 나오는 단어, 두 단어 구절만 남김. 불용어는 `ReviewKeywordExtractor.STOPWORDS`. "☐ Easy ☑ Hard" 같은 체크리스트 양식 리뷰(약 7천 개)는 양식 문구(NASA, potato 등)가 키워드로 나와서 추출과 IDF 표본에서 뺌(`isChecklist`). IDF 표본 통계는 앱 시작 때 별도 스레드로 미리 만듦(약 5초)
- 플레이어 니즈(REV-003): 검색 결과 유사 게임 중 보유자가 많은 20개(같은 개발사는 2개까지, `needsGames`)의 리뷰를 합쳐 좋아하는 점, 불만인 점 각 10개를 검색 화면에 표시. 게임 이름 단어, 검색한 소재 단어, 고유명사(대문자로 시작해 쓰인 비율 60% 이상)는 제외. 니즈 위에 분석한 리뷰의 작성 시기(최근 1년, 1~3년, 3년 넘음 비율, `ReviewAge`)를 보여 주고, 3년 넘은 리뷰가 30% 이상이면 "도움이 됨" 순이라 지금 버전에서는 고쳐진 불만일 수 있다고 안내(전체 리뷰의 66%가 3년 넘음)
- 니즈 화면(REV-004): 키워드를 누르면 실제 리뷰 문장 예시 3개(도움 많은 리뷰부터, 서로 다른 게임 우선). 예시를 보고 엉뚱한 뜻으로 쓰인 단어(every single, loads of 등)는 불용어에 추가
- 니즈 한눈에 보기(REV-005): 한 줄 요약 + 분야별 요약(키워드를 사전 3번째 열의 분야로 묶고, 그 분야 키워드가 나온 리뷰 수를 한 번씩만 셈). 화면 조각은 `templates/fragments/needs.html` (검색, 게임 페이지 공통)
- 게임 페이지(REV-006): `/games/{appId}` 게임 정보 + 그 게임 리뷰 100개 분석. 유사 게임 표와 대시보드 상위 게임은 [리뷰 분석] 버튼, 기준 게임과 블루오션 대표 게임은 이름을 누르면 이동
  - 맨 위 스토어 짧은 설명은 Steam에 공식 한국어 설명이 있으면 한국어(`GameDescriptionService`). 페이지를 처음 열 때 `appdetails?l=koreana&filters=basic`로 받아 `GM_GAME.SHORT_DESCRIPTION_KO`에 저장하고 다음부터는 저장한 값을 씀. Steam은 한국어 설명이 없으면 영어를 그대로 주므로 한글이 있을 때만 저장하고, 없으면 영어 설명 옆에 "(영어 원문)" 표시(`DESCRIPTION_KO_CHECKED_AT`을 남겨 다시 부르지 않음). 받기에 실패하면 10분 동안 다시 부르지 않음. 2026-11-24 보유자 상위 60개 중 40개가 한국어(Stardew Valley, Terraria는 영어만)
  - 영어 설명(`SHORT_DESCRIPTION`)은 검색의 이름, 설명 일치 가산점에 쓰므로 그대로 둠

### 차별화 B: 블루오션 조합 추천

- 태그 조합 통계(OPP-001): 새벽 자동 수집 마지막 단계에서 `GM_TAG_PAIR_STAT` 다시 계산 (관리자 화면 버튼으로도 가능)
- 기회 점수(OPP-002) = 수요 백분위(보유자, 리뷰 수 중앙값) - 공급 백분위(게임 수). 한 회사 게임이 40% 이상인 조합은 시리즈 쏠림으로 제외, 최근 3년 출시 비중 40% 이상은 경쟁 증가 표시
- 분석 리포트 추천(OPP-003): 검색어와 매칭된 소재 태그에 더했을 때 기회 점수가 높은 태그 5개, 대표 게임 3개, 누르면 그 조합(쉼표 검색)으로 다시 분석
- 대시보드 기회 조합 Top 10(OPP-004): 전체 조합 중 기회 점수 상위 10개 (시리즈 쏠림 제외, 한 태그는 한 번만). 표와 설명은 `templates/fragments/blue-ocean.html` 공통
- 조합 링크는 태그 이름을 큰따옴표로 감싼 검색어(`"Building", "Co-op Campaign"`)를 써서 그 태그만 정확히 찾음 (따옴표 없으면 Building이 Deckbuilding에도 걸림)
- Steam 전체 게임 수(OPP-005, `SteamShareService`): 우리 DB는 보유자 상위 1만 개라 "게임이 적은 조합"이 Steam 전체로는 많을 수 있음. 그래서 화면에 보이는 조합만 Steam 스토어 검색(`search/results`의 `total_count`, 태그 이름은 `IStoreService/GetTagList`로 Steam 태그 번호로 바꿈)으로 Steam 전체 게임 수를 받아 "Steam 전체 N개 중 상위권 M개 (비율)"로 표시. 평균(Steam 약 19만 개 중 1만 개, 약 5.4%)보다 낮으면 주황색
  - `GM_STEAM_PAIR_COUNT`에 30일 저장해 다시 씀. 화면 하나에서 새로 받는 시간은 6초까지, 호출 간격 0.3초, 받기에 실패하면 10분 동안 다시 부르지 않음(인터넷이 끊겨도 화면이 느려지지 않게)
  - Steam에 없는 옛 태그가 들어간 조합, Steam이 0개로 준 조합은 "-". 로그인 없이 검색하므로 성인 게임은 Steam 전체 수에서 빠짐
- 키워드 한글 보기: `resources/review/keywords-ko.tsv` (영어 TAB 한글 TAB 분야, 약 1,870개. 2026-11-23 태그 467개 검색과 보유자 상위 게임 1,500개 페이지를 점검해 한글이 없던 키워드를 채워서 검색 화면은 영어로 남는 키워드 0개, 게임 페이지는 약 75%가 한글. 다른 게임 이름은 한글 이름, 뜻 없이 끼어들던 말은 `STOPWORDS`로). 화면의 [한글 | English] 버튼으로 전환. 영어로 남는 키워드가 보이면 이 파일에 한 줄 추가하면 됨(복수형은 단수 하나로 충분)
- `GM_GAME.CURRENT_PLAYERS` 가 null 이면 Steam이 동시접속자 데이터를 주지 않는 게임 (404, result 42). API 키가 있으면 함께 보내고, 연결 오류 로그에서는 키를 가림
- 참고: 1페이지(상위 1,000개)는 모두 보유자 100만 이상인 인기작. 시장 분석에는 소규모 게임도 필요해서 지금은 10페이지(보유자 상위 1만 개)를 받음

## 설정 파일

- `src/main/resources/application.yml` : DB, JPA, 포트 등 공통 설정
- `src/main/resources/application-secret.yml` : JWT 키, Steam API 키 (공유, 제출 시 제외)
  - 없으면 `application-secret.yml.example` 을 복사해서 만듦
  - Steam API 키: https://steamcommunity.com/dev/apikey (도메인은 `localhost` 입력)
  - 키 없이도 게임 상세, 리뷰, SteamSpy 호출은 동작함. 전체 앱 목록(`IStoreService/GetAppList`) 조회에만 필요

## DB 테이블 (JPA가 자동 생성, `ddl-auto: update`)

기존 `T_MEMBER`, `T_BOARD` 와 겹치지 않도록 `GM_` 접두어 사용

| 테이블 | 엔티티 | 설명 |
|---|---|---|
| GM_MEMBER | Member | 회원 |
| GM_INTEREST_KEYWORD | InterestKeyword | 관심 소재 (회원 1:N) |
| GM_SEARCH_HISTORY | SearchHistory | 조회 이력 (회원 1:N) |
| GM_GAME | Game | Steam 게임 (PK = appid) |
| GM_TAG | Tag | 장르(GENRE)/유저 태그(TAG) |
| GM_GAME_TAG | GameTag | 게임 N:M 태그, `votes` = 태그 투표수 (태그 벡터 가중치) |
| GM_REVIEW | Review | Steam 리뷰 본문 (게임 1:N, 추천 여부, 도움 수, 플레이 시간) |
| GM_TAG_PAIR_STAT | TagPairStat | 태그 두 개 조합 통계와 기회 점수 (태그 1:N, 게임 5개 이상 조합만, 새벽마다 다시 계산) |
| GM_STEAM_PAIR_COUNT | SteamPairCount | 태그 조합별 Steam 전체 게임 수 (OPP-005, 30일 저장, Steam 전체 행은 태그 0, 0) |
| GM_COLLECT_RUN | CollectRun | 자동 수집 실행 기록 (시작, 종료, 상태, 결과, 버튼 실행 여부) |

## 패키지 구조

기능별 패키지 1개에 그 기능의 엔티티, 리포지토리, 서비스, 컨트롤러를 모두 둠 (기능이 늘면 패키지도 1개씩만 늘어남)

```
kr.ac.kopo.gamemarket
├─ GameMarketApplication   실행 클래스
├─ analysis  AnalysisController(메인 대시보드 /, 검색 /search), MarketAnalysisService(유사도, 리포트, 대시보드),
│            TagMatcher(키워드 → 태그, 한글 사전), TagKorean(태그 한글 이름), GameMatcher(게임 이름, 한글 이름 사전),
│            GameDataCache(분석 데이터 캐시), GameInfo, GameDetail, GameDescriptionService(게임 페이지 한국어 설명),
│            SearchResult, MarketReport, Dashboard, Fmt(만/억 표시)
├─ config    SecurityConfig, AppProperties, JwtProperties, SteamProperties, CollectProperties
├─ auth      JwtProvider(발급/검증), JwtAuthenticationFilter, LoginMember, LoginMemberAdvice
├─ member    Member, Role, MemberRepository, MemberService, AdminInitializer,
│            MemberController(가입, 로그인), MyPageController(마이 페이지), AuthApiController(JSON),
│            SignupForm, LoginForm, NicknameForm, PasswordChangeForm
├─ game      Game, Tag, TagType, GameTag + 각 Repository
├─ interest  InterestKeyword, SearchHistory + 각 Repository, InterestService, InterestForm
├─ review    Review, ReviewRepository, ReviewText (플레이어 니즈 분석, 차별화 A),
│            ReviewKeywordExtractor(TF-IDF 키워드 추출), ReviewKeywordService(IDF 표본 통계 캐시),
│            PlayerNeeds(플레이어 니즈), ReviewAge(리뷰 작성 시기), KeywordDictionary(키워드 한글, 분야 사전), NeedCategory(분야)
├─ opportunity  TagPairStat, TagPairCalculator(태그 조합 통계, 기회 점수), OpportunityService(블루오션 추천, Top 10),
│               BlueOcean, SteamShareService(Steam 전체 게임 수), SteamPairCount + 각 Repository (차별화 B)
└─ collect   SteamApiClient(외부 API), CollectJob(백그라운드 수집), GameCollectService(DB 저장),
             CollectScheduler(새벽 자동 수집), CollectRun(자동 수집 기록), SteamParser(날짜, 보유자 변환, 리뷰 본문 정리),
             AdminCollectController(/admin/collect)
```

## 주의사항

- **Oracle 드라이버는 `ojdbc11 21.23.0.0` 으로 고정.** Boot 기본값(23.x)은 로컬 XE 21c 접속 시 `ORA-12564` 발생
- Steam `appdetails` 는 영문(`l=english`)으로 받음. 장르명을 SteamSpy 태그(영문)와 맞추고 출시일 파싱을 쉽게 하기 위함 (게임 페이지의 한국어 설명만 `l=koreana`로 따로 받음)
- 호출 제한: 스토어 `appdetails` 5분에 약 200회, SteamSpy 초당 1회, Steam Web API(동시접속자, 리뷰) 하루 10만 회 → 대량 수집 시 간격 필요
