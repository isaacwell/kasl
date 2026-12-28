package dev.isaacwell.kasl.access.internal;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Locale;

import dev.isaacwell.kasl.i18n.KstTime;

/**
 * IP 규칙의 만료 시각을 "언제까지"의 글로 만든다.
 *
 * <p>
 * 만료일을 날짜로 정한 규칙은 그날이 끝나는 자정에 만료된다. 그 시각을 그대로 적으면 정한 날의 다음 날로 보이므로 정한 날짜만 적는다. 시각까지 정한 규칙(서버 명령)은 시각까지 적는다.
 */
public final class IpRuleExpiry {

    private IpRuleExpiry() {
    }

    /**
     * 규칙을 적용하는 마지막 날이나 시각. 부르는 쪽이 "까지"를 붙인다.
     */
    public static String lastDayOrTime(Instant expiresAt, Locale locale) {
        ZonedDateTime at = KstTime.toDateTime(expiresAt);
        return at.toLocalTime()
                .equals(LocalTime.MIDNIGHT)
                        ? KstTime.formatDate(at.toLocalDate()
                                .minusDays(1), locale)
                        : KstTime.format(expiresAt, locale);
    }
}
