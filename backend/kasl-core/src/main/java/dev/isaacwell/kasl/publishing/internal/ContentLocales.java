package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.internal.ContentTables.LocaleCount;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;

/**
 * 글의 언어와 사이트 언어 목록({@code kasl.i18n.locales})을 맞대어 보는 곳.
 *
 * <p>
 * 사이트 언어 목록에서 언어를 빼면(꺼진 언어) 그 언어로 쓴 글은 공개 화면에서 사라지지만 DB에는 남는다. 법에 근거가 없으므로 지우지 않는다. 대신 관리자가 알 수 있게 앱 시작 때 WARN 로그를 남기고,
 * 대시보드에 점검 알림 {@code disabled-locale-content}을 콘텐츠 종류마다 늘 띄운다(그 종류 메뉴의 담당자에게도). 관리자 목록의 언어 필터는 꺼진 언어도 고를 수
 * 있다({@link #view()}).
 */
public class ContentLocales {

    private static final Logger log = LoggerFactory.getLogger(ContentLocales.class);

    private final ContentTypes types;

    private final ContentTables tables;

    private final KaslLocales locales;

    private final MessageSource messages;

    public ContentLocales(ContentTypes types, ContentTables tables, KaslLocales locales, MessageSource messages) {
        this.types = types;
        this.tables = tables;
        this.locales = locales;
        this.messages = messages;
    }

    /**
     * 관리자 목록의 언어 표시와 필터가 쓰는 값.
     *
     * @param locales
     *            사이트 언어. 설정에 적은 순서라 첫 번째가 기본 언어가 아닐 수도 있다
     * @param disabled
     *            사이트 언어 목록에 없는데 글(휴지통의 글 포함)이 있는 언어. 언어 표기 순
     */
    public record ContentLocalesView(List<String> locales, List<String> disabled) {

        /** 목록을 고칠 수 없게 복사한다. */
        public ContentLocalesView {
            locales = List.copyOf(locales);
            disabled = List.copyOf(disabled);
        }
    }

    /**
     * 꺼진 언어로 쓴 글이 있는 콘텐츠 종류 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param counts
     *            꺼진 언어마다 휴지통에 없는 글 수(언어 표기 순)
     */
    public record DisabledContent(ContentType<?> type, Map<String, Long> counts) {

        /** 고칠 수 없게 복사한다. */
        public DisabledContent {
            counts = Collections.unmodifiableMap(new LinkedHashMap<>(counts));
        }

        /** 모든 꺼진 언어의 글 수. */
        public long total() {
            return counts.values()
                    .stream()
                    .mapToLong(Long::longValue)
                    .sum();
        }
    }

    /**
     * 사이트 언어와 꺼진 언어 목록.
     */
    public ContentLocalesView view() {
        TreeSet<String> disabled = new TreeSet<>();
        for (ContentType<?> type : types.all()) {
            for (LocaleCount count : tables.localeCounts(type, true)) {
                if (!enabled(count.locale())) {
                    disabled.add(count.locale());
                }
            }
        }
        return new ContentLocalesView(locales.tags(), new ArrayList<>(disabled));
    }

    /**
     * 꺼진 언어로 쓴 글(휴지통의 글은 빼고)이 있는 콘텐츠 종류. 등록한 순서.
     */
    public List<DisabledContent> disabledContent() {
        List<DisabledContent> result = new ArrayList<>();
        for (ContentType<?> type : types.all()) {
            Map<String, Long> counts = new LinkedHashMap<>();
            for (LocaleCount count : tables.localeCounts(type, false)) {
                if (!enabled(count.locale())) {
                    counts.put(count.locale(), count.count());
                }
            }
            if (!counts.isEmpty()) {
                result.add(new DisabledContent(type, counts));
            }
        }
        return result;
    }

    /**
     * 점검 알림: 꺼진 언어의 글이 있는 종류마다 하나. 그 종류 메뉴의 담당자도 본다.
     */
    public List<ReviewAlert> reviewAlerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        for (DisabledContent content : disabledContent()) {
            long total = content.total();
            int count = (int) Math.min(Integer.MAX_VALUE, total);
            alerts.add(new ReviewAlert(
                    ContentLocaleAlertType.DISABLED_LOCALE_CONTENT, "found", count, null, List.of(count,
                            typeName(content.type()), languageNames(content.counts()
                                    .keySet())),
                    content.type()
                            .menu()));
        }
        return alerts;
    }

    /**
     * 앱 시작 때 꺼진 언어의 글을 WARN 로그로 알린다. DB를 읽지 못하면 그 사실만 남기고 넘어간다(시작을 막지 않는다).
     */
    public void warnOnStart() {
        try {
            for (DisabledContent content : disabledContent()) {
                log.warn(
                        "사이트 언어 목록(kasl.i18n.locales={})에 없는 언어로 쓴 글이 남아 있습니다: 콘텐츠 종류 {}, {}. 공개 화면에는 보이지 않고 지우지도 않습니다. "
                                + "다시 보이려면 그 언어를 목록에 더하고, 필요 없으면 관리자 화면의 목록(언어 필터)에서 휴지통으로 옮기세요",
                        locales.tags(),
                        content.type()
                                .type(),
                        content.counts());
            }
        } catch (RuntimeException e) {
            log.warn("꺼진 언어의 글을 확인하지 못했습니다", e);
        }
    }

    private boolean enabled(String tag) {
        return locales.find(tag)
                .isPresent();
    }

    private String typeName(ContentType<?> type) {
        String name = messages.getMessage(type.labelKey(), null, type.type(), KaslLocales.ADMIN_LOCALE);
        return name == null ? type.type() : name;
    }

    private static String languageNames(Iterable<String> tags) {
        List<String> names = new ArrayList<>();
        for (String tag : tags) {
            String name = Locale.forLanguageTag(tag)
                    .getDisplayName(KaslLocales.ADMIN_LOCALE);
            names.add(name.isBlank() ? tag : name);
        }
        return String.join(", ", names);
    }
}
