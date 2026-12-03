package kr.ac.kopo.gamemarket.analysis;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Steam 태그의 한글 이름 (화면 표시용)
 * 사전은 src/main/resources/tag-ko.tsv (영어 태그 이름, 탭, 한글 이름)
 * DB와 분석 로직은 영어 이름 그대로 쓰고, 화면에 보여줄 때만 "블랙 코미디 (Dark Humor)"처럼 붙임
 */
public final class TagKorean {

	private TagKorean() {
	}

	private static final Map<String, String> NAMES = load();

	private static Map<String, String> load() {
		Map<String, String> names = new LinkedHashMap<>();
		InputStream in = TagKorean.class.getResourceAsStream("/tag-ko.tsv");
		if (in == null) {
			return Collections.emptyMap();
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split("\t");
				if (parts.length == 2) {
					names.put(parts[0].trim(), parts[1].trim());
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return Collections.unmodifiableMap(names);
	}

	/**
	 * 한글 이름 (사전에 없으면 null)
	 */
	public static String of(String tagName) {
		return tagName == null ? null : NAMES.get(tagName);
	}

	/**
	 * 화면 표시용 이름: "블랙 코미디 (Dark Humor)", 사전에 없으면 영어 이름 그대로 (RPG, FPS 등)
	 */
	public static String label(String tagName) {
		String ko = of(tagName);
		return ko == null ? tagName : ko + " (" + tagName + ")";
	}

	/**
	 * 영어 이름 → 한글 이름 전체 (한글 이름 검색용)
	 */
	static Map<String, String> all() {
		return NAMES;
	}
}
