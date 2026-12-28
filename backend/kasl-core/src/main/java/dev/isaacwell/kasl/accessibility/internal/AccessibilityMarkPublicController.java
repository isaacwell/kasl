package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증마크의 공개 API. 유효기간 안이면 마크와 인증 정보를, 아니면 {@code mark: null}을 낸다. 모든 공개 페이지의 첫 HTML에 같은 응답이 실려
 * ({@link AccessibilityMarkLayoutData}) 화면은 이 API를 따로 부르지 않는다.
 */
@RestController
public class AccessibilityMarkPublicController {

    /** 공개 API의 주소. */
    public static final String PATH = "/api/public/accessibility-mark";

    private final AccessibilityMarks marks;

    private final KaslLocales locales;

    /**
     * @param marks
     *            인증마크
     * @param locales
     *            사이트 언어
     */
    public AccessibilityMarkPublicController(AccessibilityMarks marks, KaslLocales locales) {
        this.marks = marks;
        this.locales = locales;
    }

    /**
     * 지금 보일 인증마크. <b>기본 언어의 화면에만</b> 낸다: 심사 지침은 외국어 사이트를 언어별로 별도의 사이트로 보고, 인증에 합격한 사이트에만 마크를 붙이게 한다. 등록할 수 있는 인증은 하나이므로
     * 다른 언어의 화면에까지 내면 인증받지 않은 사이트의 표시(「디지털포용법」 제22조 ③, 과태료)가 될 수 있다.
     *
     * @param locale
     *            보는 화면의 언어(쿼리 {@code locale}, 없으면 기본 언어)
     */
    @GetMapping(PATH)
    public AccessibilityMarkView accessibilityMark(Locale locale) {
        if (!locales.defaultLocale()
                .equals(locale)) {
            return new AccessibilityMarkView(null);
        }
        return new AccessibilityMarkView(marks.notice()
                .orElse(null));
    }
}
