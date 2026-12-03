package kr.ac.kopo.gamemarket.analysis;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.ac.kopo.gamemarket.auth.LoginMember;
import kr.ac.kopo.gamemarket.interest.InterestService;
import kr.ac.kopo.gamemarket.opportunity.OpportunityService;
import kr.ac.kopo.gamemarket.opportunity.SteamShareService;
import tools.jackson.databind.json.JsonMapper;

/**
 * 메인 대시보드(/), 키워드 검색 + 시장성 리포트(/search)
 * 비로그인도 사용 가능, 로그인하면 조회 이력이 쌓이고 관심 소재로 저장할 수 있음
 */
@Controller
public class AnalysisController {

	// 검색어 최대 길이
	private static final int MAX_QUERY = 100;

	// 메인 화면 예시 키워드 (소재 키워드 + 게임 이름)
	private static final List<String> EXAMPLES = List.of("농장 경영", "roguelike", "좀비 생존", "덱빌딩", "open world", "Stardew Valley", "메이플스토리");

	@Autowired
	private MarketAnalysisService analysisService;

	@Autowired
	private InterestService interestService;

	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	private OpportunityService opportunityService;

	@Autowired
	private SteamShareService steamShareService;

	@GetMapping("/")
	public String dashboard(@AuthenticationPrincipal LoginMember loginMember, Model model) {
		Dashboard dashboard = analysisService.dashboard();
		model.addAttribute("dashboard", dashboard);
		model.addAttribute("chartJson", jsonMapper.writeValueAsString(dashboard.charts()));
		model.addAttribute("examples", EXAMPLES);
		// 기회 조합에 Steam 전체 게임 수를 붙임 (OPP-005)
		model.addAttribute("topOpportunities", steamShareService.attach(opportunityService.topOpportunities()));
		if (loginMember != null) {
			// 내 관심 소재 바로가기
			model.addAttribute("interests", interestService.getInterests(loginMember.email()));
		}
		return "index";
	}

	@GetMapping("/search")
	public String search(@RequestParam(value = "q", required = false) String q,
			@AuthenticationPrincipal LoginMember loginMember, Model model) {
		String query = normalize(q);
		if (query.isEmpty()) {
			return "redirect:/";
		}

		SearchResult result = analysisService.search(query);
		if (loginMember != null) {
			interestService.addHistory(loginMember.email(), query, result.count());
		}

		model.addAttribute("result", result);
		model.addAttribute("report", result.report());
		model.addAttribute("chartJson", jsonMapper.writeValueAsString(result.report().charts()));
		// 표에는 상위 50개만
		model.addAttribute("topGames", result.games().stream().limit(50).toList());
		if (result.count() > 0) {
			model.addAttribute("needs", analysisService.playerNeeds(result));
			model.addAttribute("blueOcean", steamShareService.attach(opportunityService.recommend(result)));
		}
		return "analysis/search";
	}

	/**
	 * 게임 페이지: 게임 하나의 정보 + 그 게임 리뷰 분석 (교수님 피드백 2026-11-11 "게임을 고르면 리뷰 분석 결과")
	 * 분석 대상이 아닌 게임(DLC, 미수집 등)이면 404
	 */
	@GetMapping("/games/{appId}")
	public String game(@PathVariable("appId") long appId, Model model) {
		GameDetail detail = analysisService.gameDetail(appId);
		if (detail == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "분석 대상 게임이 아닙니다.");
		}
		model.addAttribute("detail", detail);
		model.addAttribute("g", detail.game());
		model.addAttribute("needs", detail.needs());
		return "analysis/game";
	}

	/**
	 * 검색한 키워드를 관심 소재로 저장 (로그인 필요)
	 */
	@PostMapping("/search/save")
	public String saveInterest(@RequestParam("q") String q, @AuthenticationPrincipal LoginMember loginMember,
			RedirectAttributes ra) {
		String query = normalize(q);
		String back = "/search?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
		if (loginMember == null) {
			return "redirect:/login?redirect=" + URLEncoder.encode(back, StandardCharsets.UTF_8);
		}
		try {
			interestService.addInterest(loginMember.email(), query);
			ra.addFlashAttribute("message", "관심 소재로 저장했습니다. 마이 페이지에서 확인할 수 있습니다.");
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:" + back;
	}

	private static String normalize(String q) {
		if (q == null) {
			return "";
		}
		String s = q.trim().replaceAll("\\s+", " ");
		return s.length() > MAX_QUERY ? s.substring(0, MAX_QUERY) : s;
	}
}
