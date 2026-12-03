package kr.ac.kopo.gamemarket.collect;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import kr.ac.kopo.gamemarket.game.GameRepository;
import kr.ac.kopo.gamemarket.game.GameTagRepository;
import kr.ac.kopo.gamemarket.game.TagRepository;
import kr.ac.kopo.gamemarket.opportunity.TagPairStatRepository;
import kr.ac.kopo.gamemarket.review.ReviewRepository;

/**
 * 관리자 - Steam 데이터 수집 (ADMIN 권한 필요, SecurityConfig 참고)
 */
@Controller
@RequestMapping("/admin/collect")
public class AdminCollectController {

	@Autowired
	private CollectJob collectJob;

	@Autowired
	private GameRepository gameRepository;

	@Autowired
	private TagRepository tagRepository;

	@Autowired
	private GameTagRepository gameTagRepository;

	@Autowired
	private CollectScheduler collectScheduler;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private TagPairStatRepository tagPairStatRepository;

	@Autowired
	private CollectRunRepository collectRunRepository;

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	@GetMapping
	public String page(Model model) {
		model.addAttribute("stats", stats());
		model.addAttribute("status", collectJob.getStatus());
		model.addAttribute("auto", auto());
		model.addAttribute("runs", collectRunRepository.findTop7ByOrderByStartedAtDesc());
		return "admin/collect";
	}

	// 화면에서 2초마다 호출하는 진행 상황
	@GetMapping("/status")
	@ResponseBody
	public Map<String, Object> status() {
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("status", collectJob.getStatus());
		result.put("stats", stats());
		result.put("auto", auto());
		return result;
	}

	// 새벽 자동 수집: 다음 실행 시각, 마지막 결과
	private Map<String, String> auto() {
		Map<String, String> auto = new LinkedHashMap<>();
		auto.put("nextRun", collectScheduler.nextRun());
		String last = collectJob.getLastAutoResult();
		auto.put("lastResult", last == null ? "아직 실행 기록 없음" : last);
		LocalDateTime pairsAt = tagPairStatRepository.findLastCalculatedAt();
		auto.put("tagPairsAt", pairsAt == null ? "아직 계산 전" : pairsAt.format(TIME));
		return auto;
	}

	// 태그 조합 통계 다시 계산 (OPP-001, 새벽 자동 수집 마지막 단계와 같음)
	@PostMapping("/tag-pairs")
	public String tagPairs(RedirectAttributes ra) {
		if (!collectJob.startTagPairs()) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	@PostMapping("/seed")
	public String seed(@RequestParam("pages") int pages, RedirectAttributes ra) {
		pages = Math.max(1, Math.min(pages, 50));
		if (!collectJob.startSeed(pages)) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	@PostMapping("/detail")
	public String detail(@RequestParam("limit") int limit, RedirectAttributes ra) {
		limit = Math.max(1, Math.min(limit, 20000));
		if (!collectJob.startDetail(limit)) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	@PostMapping("/players")
	public String players(RedirectAttributes ra) {
		if (!collectJob.startPlayers()) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	@PostMapping("/reviews")
	public String reviews(@RequestParam("limit") int limit, RedirectAttributes ra) {
		limit = Math.max(1, Math.min(limit, 20000));
		if (!collectJob.startReviews(limit)) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	// 새벽 자동 수집과 같은 순서를 지금 바로 실행
	@PostMapping("/auto")
	public String auto(RedirectAttributes ra) {
		if (!collectScheduler.runNow()) {
			ra.addFlashAttribute("error", "이미 수집 작업이 실행 중입니다.");
		}
		return "redirect:/admin/collect";
	}

	@PostMapping("/stop")
	public String stop() {
		collectJob.stop();
		return "redirect:/admin/collect";
	}

	// DB 현황
	private Map<String, Long> stats() {
		Map<String, Long> stats = new LinkedHashMap<>();
		stats.put("gameCount", gameRepository.count());
		stats.put("detailDone", gameRepository.countByCollectedAtIsNotNull());
		stats.put("detailPending", gameRepository.countByCollectedAtIsNull());
		stats.put("tagCount", tagRepository.count());
		stats.put("gameTagCount", gameTagRepository.count());
		stats.put("playersChecked", gameRepository.countByPlayersCheckedAtIsNotNull());
		stats.put("reviewGames", gameRepository.countByReviewsCollectedAtIsNotNull());
		stats.put("reviewCount", reviewRepository.count());
		stats.put("tagPairCount", tagPairStatRepository.count());
		return stats;
	}
}
