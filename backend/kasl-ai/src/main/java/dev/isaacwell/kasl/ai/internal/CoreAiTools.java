package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiTaskPermission;
import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.AiToolAudience;
import dev.isaacwell.kasl.ai.AiToolContext;
import dev.isaacwell.kasl.ai.AiToolException;
import dev.isaacwell.kasl.ai.AiToolSummary;
import dev.isaacwell.kasl.ai.AiTools;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskUsageView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiUsageView;
import dev.isaacwell.kasl.publishing.PublicContentSearch;
import dev.isaacwell.kasl.publishing.PublicContentSearch.Hit;
import dev.isaacwell.kasl.publishing.TranslationViews.Entry;
import dev.isaacwell.kasl.publishing.TranslationViews.LocaleSlot;
import dev.isaacwell.kasl.publishing.TranslationViews.Overview;
import dev.isaacwell.kasl.publishing.Translations;
import java.util.List;
import java.util.Map;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.ForbiddenException;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 코어가 주는 대화 도구. 서비스 메서드를 자동으로 노출하지 않고 여기서 명시적으로 고른 것만이다.
 *
 * <ul>
 * <li>{@code usage_summary}(조회, 최고관리자): 이번 달 AI 사용량.
 * <li>{@code translation_status}(조회): 글의 번역 현황. 권한은 그 글의 메뉴 조회 권한이다.
 * <li>{@code create_translation_draft}(변경): 원문을 복사한 번역 임시 글. 관리자가 확인해야 실행되고, 권한은 그 글의 메뉴 만들기 권한이다.
 * <li>{@code search_public_content}(방문자, 조회): 공개된 콘텐츠의 키워드 검색.
 * </ul>
 */
public final class CoreAiTools {

    /** 도구 이름: AI 사용량 조회. */
    public static final String USAGE_SUMMARY = "usage_summary";

    /** 도구 이름: 번역 현황 조회. */
    public static final String TRANSLATION_STATUS = "translation_status";

    /** 도구 이름: 번역 글 만들기. */
    public static final String CREATE_TRANSLATION_DRAFT = "create_translation_draft";

    /** 도구 이름: 공개 콘텐츠 검색. */
    public static final String SEARCH_PUBLIC_CONTENT = "search_public_content";

    private static final String TYPE_ID_SCHEMA = """
            {"type":"object","properties":{"type":{"type":"string","description":"콘텐츠 종류 이름(예: board-post)"},
             "id":{"type":"integer","description":"글 id"}},"required":["type","id"],"additionalProperties":false}""";

    private CoreAiTools() {
    }

    /** 이번 달 AI 사용량(최고관리자): 요청 수와 토큰 수. */
    public static AiTool usageSummary(AiUsageReports reports) {
        return AiTools.read(USAGE_SUMMARY, AiToolAudience.ADMIN,
                "이번 달 AI의 요청 수와 토큰 수, 작업별 요청·실패 수를 돌려준다. 금액은 공급자의 콘솔에서 본다.", """
                        {"type":"object","properties":{},"additionalProperties":false}""", "kasl.ai.tool.usage-summary",
                AiTaskPermission.superAdmin(), (context, arguments) -> {
                    AiUsageView view = reports.month(reports.currentMonth());
                    StringBuilder text = new StringBuilder();
                    text.append(view.month())
                            .append(": 요청 ")
                            .append(view.requests())
                            .append("건, 입력 토큰 ")
                            .append(view.inputTokens())
                            .append(", 출력 토큰 ")
                            .append(view.outputTokens())
                            .append('\n');
                    for (AiTaskUsageView task : view.tasks()) {
                        text.append("- ")
                                .append(task.label())
                                .append(": 요청 ")
                                .append(task.requests())
                                .append("건, 실패 ")
                                .append(task.failures())
                                .append("건, 토큰 ")
                                .append(task.inputTokens() + task.outputTokens())
                                .append('\n');
                    }
                    for (AiDtos.AiQuotaView quota : view.quota()) {
                        text.append("- 공급자의 사용 한도에 닿은 키: ")
                                .append(quota.key())
                                .append(" (")
                                .append(quota.since())
                                .append(")\n");
                    }
                    return text.toString();
                });
    }

    /** 번역 현황 조회. */
    public static AiTool translationStatus(Translations translations) {
        return AiTools.read(TRANSLATION_STATUS, AiToolAudience.ADMIN,
                "글 하나의 번역 현황을 언어별로 돌려준다(어느 언어판이 있는지, 상태, AI 번역 여부).",
                TYPE_ID_SCHEMA, "kasl.ai.tool.translation-status", AiTaskPermission.anyAdmin(), (context,
                        arguments) -> {
                    Overview overview = translations.overview(context.requireAdmin(), string(arguments, "type"),
                            number(arguments, "id"));
                    StringBuilder text = new StringBuilder();
                    text.append("원문 언어 ")
                            .append(overview.locale())
                            .append(overview.translatable() ? ", 번역 만들기 가능\n" : ", 번역 만들기 불가\n");
                    for (LocaleSlot slot : overview.locales()) {
                        text.append("- ")
                                .append(slot.locale())
                                .append(": ");
                        if (slot.entry() == null) {
                            text.append("없음");
                        } else {
                            text.append('#')
                                    .append(slot.entry()
                                            .id())
                                    .append(' ')
                                    .append(slot.entry()
                                            .status())
                                    .append(slot.entry()
                                            .aiAssist() == null
                                                    ? ""
                                                    : ", AI 도움: " + slot.entry()
                                                            .aiAssist());
                        }
                        text.append('\n');
                    }
                    return text.toString();
                });
    }

    /**
     * 번역 글(임시) 만들기: 원문 복사. 변경 도구다. 관리자가 확인하는 요약은 종류 키·언어 코드 대신 종류 이름, 글 제목, 언어 이름("영어")으로 보인다.
     */
    public static AiTool createTranslationDraft(Translations translations, TypeNames typeNames) {
        return AiTools.write(CREATE_TRANSLATION_DRAFT,
                "글의 다른 언어판 임시 글을 원문을 그대로 복사해 만든다(번역은 하지 않는다. 번역은 사람이 하거나 화면의 번역 초안 기능을 쓴다). 실행하려면 관리자의 확인이 필요하다.", """
                        {"type":"object","properties":{"type":{"type":"string"},"id":{"type":"integer"},
                         "locale":{"type":"string","description":"만들 언어(BCP 47, 예: en)"}},
                         "required":["type","id","locale"],"additionalProperties":false}""",
                "kasl.ai.tool.create-translation-draft", AiTaskPermission.anyAdmin(), (context, arguments) -> {
                    String type = string(arguments, "type");
                    long id = number(arguments, "id");
                    String language = languageName(string(arguments, "locale"));
                    String title = titleOf(translations, context, type, id);
                    return title == null
                            ? new AiToolSummary("kasl.ai.tool.create-translation-draft.summary.untitled", List.of(
                                    typeNames.name(type), String.valueOf(id), language))
                            : new AiToolSummary("kasl.ai.tool.create-translation-draft.summary", List.of(title,
                                    typeNames.name(type), String.valueOf(id), language));
                },
                (context, arguments) -> {
                    Entry created = translations.createDraft(context.requireAdmin(), string(arguments, "type"), number(
                            arguments, "id"), string(arguments, "locale"), null, null, false);
                    return languageName(created.locale()) + " 번역 글을 임시 저장 상태로 만들었습니다(글 번호 " + created.id() + "번).";
                });
    }

    /** 공개 콘텐츠 검색(방문자). */
    public static AiTool searchPublicContent(PublicContentSearch search) {
        return AiTools.read(SEARCH_PUBLIC_CONTENT, AiToolAudience.VISITOR, "사이트에 공개된 글에서 키워드로 찾는다. 제목, 본문 발췌를 돌려준다.",
                """
                        {"type":"object","properties":{"query":{"type":"string","description":"찾을 낱말이나 짧은 구절"}},
                         "required":["query"],"additionalProperties":false}""", "kasl.ai.tool.search-public-content",
                AiTaskPermission.anyAdmin(), (AiToolContext context, Map<String, Object> arguments) -> {
                    List<Hit> hits = search.search(context.locale(), string(arguments, "query"), 5);
                    if (hits.isEmpty()) {
                        return "찾은 글이 없습니다.";
                    }
                    StringBuilder text = new StringBuilder();
                    for (Hit hit : hits) {
                        text.append("- ")
                                .append(hit.title())
                                .append(": ")
                                .append(hit.excerpt())
                                .append('\n');
                    }
                    return text.toString();
                });
    }

    /** 글의 제목. 볼 권한이 없거나 없는 글이면 {@code null}(요약에는 종류와 번호만, 실행할 때 서버가 다시 막는다). */
    private static @Nullable String titleOf(Translations translations, AiToolContext context, String type, long id) {
        try {
            Overview overview = translations.overview(context.requireAdmin(), type, id);
            for (LocaleSlot slot : overview.locales()) {
                Entry entry = slot.entry();
                if (entry != null && entry.id() == id) {
                    return entry.title();
                }
            }
        } catch (NotFoundException | ForbiddenException e) {
            // 요약에는 제목 없이 보인다.
        }
        return null;
    }

    /** 언어 태그의 우리말 이름("영어"). 모르는 태그면 태그 그대로. */
    static String languageName(String tag) {
        Locale locale = Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(KaslLocales.ADMIN_LOCALE);
        return name.isBlank() || name.equalsIgnoreCase(tag) ? tag : name;
    }

    private static String string(Map<String, Object> arguments, String name) {
        Object value = arguments.get(name);
        if (value instanceof String text && !text.isBlank()) {
            return text.strip();
        }
        throw new AiToolException("입력 " + name + "이(가) 필요합니다.");
    }

    private static long number(Map<String, Object> arguments, String name) {
        Object value = arguments.get(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw new AiToolException("입력 " + name + "이(가) 필요합니다.");
    }
}
