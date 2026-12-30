package dev.isaacwell.kasl.i18n;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

/**
 * 한국 시간(KST) 도우미.
 *
 * <p>
 * 시각은 DB와 API에서 UTC 기준({@code Instant}, ISO-8601)으로 다루고, 사람에게 보일 때와 "오늘"·"이번 달" 같은 날짜 규칙을 셀 때만 한국 시간으로 바꾼다. 화면의 언어와
 * 관계없이 한국 시간으로 보여 주고, 한국어가 아닌 글에만 "KST"를 붙인다.
 */
public final class KstTime {

    /** 한국 시간대. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    /** 예약 작업의 {@code zone} 값. */
    public static final String ZONE_ID = "Asia/Seoul";

    private static final String SUFFIX = " KST";

    private KstTime() {
    }

    /**
     * 한국 시간의 오늘 날짜.
     */
    public static LocalDate today(Clock clock) {
        return toDate(clock.instant());
    }

    /**
     * 그 시각의 한국 날짜.
     */
    public static LocalDate toDate(Instant instant) {
        return instant.atZone(ZONE)
                .toLocalDate();
    }

    /**
     * 그 시각의 한국 시간.
     */
    public static ZonedDateTime toDateTime(Instant instant) {
        return instant.atZone(ZONE);
    }

    /**
     * 한국 날짜가 시작하는 시각(00:00 KST).
     */
    public static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZONE)
                .toInstant();
    }

    /**
     * 메일과 안내문에 넣을 글자: 그 언어의 날짜·시각 표기. 한국어에는 시간대를 붙이지 않고({@code 2026. 11. 27. 오후 3:00}), 다른 언어에는 "KST"를
     * 붙인다({@code Nov 27, 2026, 3:00 PM KST}). 한국 사이트의 한국어 문서는 한국 시간이 당연하지만, 외국어 독자는 자기 나라 시간으로 잘못 알 수 있어서다.
     */
    public static String format(Instant instant, Locale locale) {
        String text = localized(instant, locale);
        return isKorean(locale) ? text : text + SUFFIX;
    }

    /**
     * 언어와 관계없이 "KST"를 붙인다. 법적 기한·기간을 밖의 사람에게 알리는 통지처럼, 받는 쪽이 해외에 있을 수 있고 증거가 되는 문서에만 쓴다.
     */
    public static String formatWithZone(Instant instant, Locale locale) {
        return localized(instant, locale) + SUFFIX;
    }

    /**
     * 메일과 안내문에 넣을 날짜: 그 언어의 날짜 표기. 한국어는 화면의 날짜 포맷터({@code formatDate})와 같은 {@code 2026. 12. 20.}이고, 영어는
     * {@code Dec 20, 2026}이다. {@code LocalDate.toString()}의 {@code 2026-12-20}을 사람에게 보이지 않는다.
     */
    public static String formatDate(LocalDate date, Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(locale)
                .format(date);
    }

    private static String localized(Instant instant, Locale locale) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale)
                .format(toDateTime(instant));
    }

    private static boolean isKorean(Locale locale) {
        return "ko".equals(locale.getLanguage());
    }
}
