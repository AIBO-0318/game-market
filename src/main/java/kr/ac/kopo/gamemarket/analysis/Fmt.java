package kr.ac.kopo.gamemarket.analysis;

import java.text.DecimalFormat;

import org.springframework.stereotype.Component;

/**
 * 화면용 숫자 표시 (Thymeleaf에서 ${@fmt.korean(값)} 으로 사용)
 */
@Component("fmt")
public class Fmt {

	/**
	 * 큰 수를 만/억 단위로: 1234 → "1,234", 35000 → "3.5만", 120000000 → "1.2억"
	 */
	public String korean(double n) {
		if (n < 0) {
			return "-";
		}
		if (n < 10_000) {
			return new DecimalFormat("#,##0").format(n);
		}
		if (n < 100_000_000) {
			return trim(n / 10_000) + "만";
		}
		return trim(n / 100_000_000) + "억";
	}

	// 가격 (센트 → "$14.99", 0이면 "무료")
	public String price(long cents) {
		return cents == 0 ? "무료" : "$" + new DecimalFormat("#,##0.00").format(cents / 100.0);
	}

	// 달러 금액 (큰 수는 만/억 단위): 1500000 → "150만 달러"
	public String dollars(double usd) {
		return korean(usd) + " 달러";
	}

	// 비율 (0~1 → "42%"), 음수면 "-"
	public String percent(double ratio) {
		return ratio < 0 ? "-" : Math.round(ratio * 100) + "%";
	}

	// 태그 이름 (한글 이름이 있으면 같이): "Dark Humor" → "블랙 코미디 (Dark Humor)"
	public String tag(String name) {
		return TagKorean.label(name);
	}

	private static String trim(double v) {
		return new DecimalFormat(v >= 100 ? "#,##0" : "#,##0.#").format(v);
	}
}
