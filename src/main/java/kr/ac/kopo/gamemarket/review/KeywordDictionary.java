package kr.ac.kopo.gamemarket.review;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 리뷰 키워드 한글 뜻, 분야 사전 (플레이어 니즈 화면의 한글 보기, 분야별 요약)
 *
 * resources/review/keywords-ko.tsv 를 앱 시작 때 한 번 읽음
 * (형식: 영어 키워드 TAB 한글 뜻 TAB 분야, # 은 주석. 분야가 없으면 GAMEPLAY)
 * 키워드와 같은 기준(소문자, 복수형은 단수)으로 묶어서 찾으므로 bug 하나로 bugs도 찾음
 */
@Component
public class KeywordDictionary {

	static final String PATH = "review/keywords-ko.tsv";

	private record Entry(String korean, NeedCategory category) {
	}

	private final Map<String, Entry> entries;

	public KeywordDictionary() {
		this.entries = load();
	}

	/**
	 * 한글 뜻 (사전에 없으면 null)
	 */
	public String korean(String term) {
		Entry e = find(term);
		return e == null ? null : e.korean();
	}

	/**
	 * 분야 (사전에 없으면 OTHER: 분야 요약에 넣지 않음)
	 * 두 단어 구절이 사전에 없으면 뒤 단어, 앞 단어 순으로 찾음 (constant crashes → crashes → 버그, 최적화)
	 */
	public NeedCategory category(String term) {
		Entry e = find(term);
		if (e == null && term != null && term.contains(" ")) {
			String[] words = term.strip().split("\\s+");
			e = find(words[words.length - 1]);
			if (e == null || e.category() == NeedCategory.OTHER) {
				Entry first = find(words[0]);
				e = first != null ? first : e;
			}
		}
		return e == null ? NeedCategory.OTHER : e.category();
	}

	public int size() {
		return entries.size();
	}

	private Entry find(String term) {
		return term == null ? null : entries.get(ReviewKeywordExtractor.keyOf(term));
	}

	private static Map<String, Entry> load() {
		Map<String, Entry> map = new HashMap<>();
		try (BufferedReader reader = new BufferedReader(
				new InputStreamReader(new ClassPathResource(PATH).getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split("\t");
				if (parts.length >= 2 && !parts[1].isBlank()) {
					NeedCategory category = NeedCategory.of(parts.length >= 3 ? parts[2] : null);
					map.put(ReviewKeywordExtractor.keyOf(parts[0]), new Entry(parts[1].strip(), category));
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException("키워드 사전을 읽지 못했습니다: " + PATH, e);
		}
		return Map.copyOf(map);
	}
}
