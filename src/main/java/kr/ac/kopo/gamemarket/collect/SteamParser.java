package kr.ac.kopo.gamemarket.collect;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/**
 * Steam / SteamSpy 응답 값 변환 도우미
 * (API마다 숫자가 문자열로 오기도 하고, 날짜 형식도 제각각이라 한곳에서 처리)
 */
public final class SteamParser {

	private SteamParser() {
	}

	// 일 단위 날짜: "Feb 26, 2016", "26 Feb, 2016", "February 26, 2016"
	private static final List<DateTimeFormatter> DAY_FORMATS = List.of(
			formatter("MMM d, yyyy"), formatter("d MMM, yyyy"),
			formatter("MMMM d, yyyy"), formatter("d MMMM, yyyy"));

	// 월 단위 날짜: "Feb 2016", "February 2016" → 1일로 저장
	private static final List<DateTimeFormatter> MONTH_FORMATS = List.of(
			formatter("MMM yyyy"), formatter("MMMM yyyy"));

	private static DateTimeFormatter formatter(String pattern) {
		return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH);
	}

	/**
	 * 출시일 문자열 → LocalDate
	 * "Coming soon", "To be announced", "Q1 2026" 처럼 날짜가 아니면 null
	 */
	public static LocalDate parseReleaseDate(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		String s = text.trim();

		for (DateTimeFormatter f : DAY_FORMATS) {
			try {
				return LocalDate.parse(s, f);
			} catch (DateTimeParseException ignore) {
			}
		}
		for (DateTimeFormatter f : MONTH_FORMATS) {
			try {
				return YearMonth.parse(s, f).atDay(1);
			} catch (DateTimeParseException ignore) {
			}
		}
		if (s.matches("\\d{4}")) {
			return Year.parse(s).atDay(1);
		}
		return null;
	}

	/**
	 * SteamSpy owners "1,000,000 .. 2,000,000" → {1000000, 2000000}, 형식이 다르면 null
	 */
	public static long[] parseOwners(String text) {
		if (text == null) {
			return null;
		}
		String[] parts = text.replace(",", "").split("\\.\\.");
		if (parts.length != 2) {
			return null;
		}
		try {
			return new long[] { Long.parseLong(parts[0].trim()), Long.parseLong(parts[1].trim()) };
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// 숫자 또는 숫자 문자열 → Long (빈 값/잘못된 값은 null)
	public static Long toLong(Object value) {
		if (value instanceof Number n) {
			return n.longValue();
		}
		if (value instanceof String s && !s.isBlank()) {
			try {
				return Long.parseLong(s.trim());
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return null;
	}

	public static Integer toInt(Object value) {
		Long l = toLong(value);
		return l == null ? null : (int) Math.min(l, Integer.MAX_VALUE);
	}

	// 빈 문자열은 null, 너무 길면 DB 컬럼 길이에 맞춰 자름
	public static String truncate(String s, int max) {
		if (s == null || s.isBlank()) {
			return null;
		}
		s = s.trim();
		return s.length() > max ? s.substring(0, max) : s;
	}

	/**
	 * 리뷰 본문 정리: Steam 서식 태그([b], [h1], [list], [url=...]) 제거, 공백 정리
	 */
	public static String cleanReviewText(String text) {
		if (text == null) {
			return null;
		}
		String s = text.replaceAll("\\[/?[a-zA-Z0-9*]+(=[^\\]]*)?\\]", " ")
				.replaceAll("\\s+", " ")
				.trim();
		return s.isEmpty() ? null : s;
	}

	/**
	 * UTF-8 바이트 수 기준으로 자름 (Oracle VARCHAR2 최대 4000바이트, 한글은 글자당 3바이트)
	 */
	public static String truncateBytes(String s, int maxBytes) {
		if (s == null) {
			return null;
		}
		int bytes = 0;
		int i = 0;
		while (i < s.length()) {
			int cp = s.codePointAt(i);
			int len = cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
			if (bytes + len > maxBytes) {
				return s.substring(0, i);
			}
			bytes += len;
			i += Character.charCount(cp);
		}
		return s;
	}
}
