package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingForm;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingSummary;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;

/**
 * 관리자가 사이트 설정 화면에서 바꾸는 AI 모듈의 값.
 *
 * <p>
 * 횟수 한도는 최고관리자가 사유와 함께 <b>정해 둔 범위 안에서</b> 바꾼다(바꾼 기록은 설정 저장소의 감사 기록에 남는다). 처음 값은 설정 파일({@code kasl.ai.*})의 값이다: 그 값이 범위
 * 밖이면 앱이 시작하지 않는다. 한도는 관리자 한도와 방문자 한도 두 묶음 폼으로 사유 하나와 함께 저장한다. 방문자 AI를 끈 사이트
 * ({@code kasl.ai.visitor-assistant.enabled=false})는 방문자 한도 폼 대신 "방문자 AI가 비활성화되어 있습니다"를 보인다. 용어집은 번역 용어집 메뉴의
 * {@code UPDATE} 권한으로 전용 화면({@code /ai/glossary})에서 바꾸고, 사이트 설정 화면에는 요약과 링크만 보인다.
 */
public final class AiSettings {

    /**
     * 끄기 스위치: 켜면 다시 끌 때까지 모든 AI 호출을 멈춘다. 배포 없이 바로 적용된다(사고, 비용 급증, 공급자 약관 문제에 대응). 최고관리자가 사유와 함께 바꾼다.
     */
    public static final SettingKey<Boolean> PAUSED = SettingKey.builder("kasl.ai.paused", SettingTypes.BOOLEAN, false)
            .group(SettingGroup.AI)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    /** 대체 텍스트의 이미지 전송 설정의 이름. */
    public static final String ALT_TEXT_IMAGES_NAME = "kasl.ai.alt-text.images";

    /**
     * 대체 텍스트 제안이 이미지를 AI 공급자에게 보내도 되는지. 기본은 꺼짐이다. 켜면 처리방침의 사실({@code ai.alt-text-images})에 반영되고, 화면은 누를 때마다 "이 이미지가 AI
     * 공급자에게 전송됩니다"를 확인받는다.
     */
    public static final SettingKey<Boolean> ALT_TEXT_IMAGES = SettingKey.builder(ALT_TEXT_IMAGES_NAME,
            SettingTypes.BOOLEAN, false)
            .group(SettingGroup.AI)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    /** 관리자 한도 폼. */
    public static final SettingForm ADMIN_LIMITS_FORM = SettingForm.of("ai-admin-limits",
            "kasl.settings.form.ai-admin-limits.title")
            .withHelp("kasl.settings.form.ai-admin-limits.help");

    /** 방문자 한도 폼의 id. 방문자 AI를 켰는지에 따라 폼의 정의가 다르다({@link #visitorLimitsForm(boolean)}). */
    public static final String VISITOR_LIMITS_FORM_ID = "ai-visitor-limits";

    /** 용어집 전용 화면의 관리자 주소. */
    public static final String GLOSSARY_SCREEN = "/ai/glossary";

    /** 용어집 메뉴의 키. 권한은 이 메뉴의 {@code UPDATE}다. */
    public static final String GLOSSARY_MENU = "ai-glossary";

    /** 용어집의 설정 이름. */
    public static final String GLOSSARY_NAME = "kasl.ai.translation.glossary";

    /** 관리자 한 사람의 하루 요청 수. */
    public static final String ADMIN_DAILY_REQUESTS = "kasl.ai.admin-daily-requests";

    /** 관리자 챗봇의 대화 하나의 질문 수. */
    public static final String ADMIN_MAX_MESSAGES = "kasl.ai.admin-assistant.max-messages";

    /** 방문자 한 사람의 분당 질문 수. */
    public static final String VISITOR_IP_PER_MINUTE = "kasl.ai.visitor-assistant.ip-per-minute";

    /** 방문자 한 사람의 하루 질문 수. */
    public static final String VISITOR_IP_PER_DAY = "kasl.ai.visitor-assistant.ip-per-day";

    /** 브라우저 세션 하나의 하루 질문 수. */
    public static final String VISITOR_SESSION_PER_DAY = "kasl.ai.visitor-assistant.session-per-day";

    /** 사이트 전체(모든 방문자)의 하루 질문 수. */
    public static final String VISITOR_SITE_PER_DAY = "kasl.ai.visitor-assistant.site-per-day";

    /** 방문자 대화 하나의 질문 수. */
    public static final String VISITOR_MAX_QUESTIONS = "kasl.ai.visitor-assistant.max-questions";

    private final SettingKey<Long> adminDailyRequests;

    private final SettingKey<Long> adminMaxMessages;

    private final SettingKey<Long> visitorPerMinute;

    private final SettingKey<Long> visitorPerDay;

    private final SettingKey<Long> visitorSessionPerDay;

    private final SettingKey<Long> visitorSitePerDay;

    private final SettingKey<Long> visitorMaxQuestions;

    private final SettingKey<AiGlossary> glossary;

    /**
     * 설정 파일의 값을 처음 값으로 키를 만든다.
     *
     * @throws IllegalArgumentException
     *             처음 값이 정해 둔 범위 밖일 때(앱이 시작하지 않는다)
     */
    public AiSettings(AiProperties properties) {
        this.adminDailyRequests = limit(ADMIN_DAILY_REQUESTS, properties.adminDailyRequests(), 0, 1_000,
                ADMIN_LIMITS_FORM);
        this.adminMaxMessages = limit(ADMIN_MAX_MESSAGES, properties.adminAssistant()
                .maxMessages(), 1, 200, ADMIN_LIMITS_FORM);
        AiProperties.VisitorAssistant visitor = properties.visitorAssistant();
        SettingForm visitorForm = visitorLimitsForm(visitor.enabled());
        this.visitorPerMinute = limit(VISITOR_IP_PER_MINUTE, visitor.ipPerMinute(), 1, 60, visitorForm);
        this.visitorPerDay = limit(VISITOR_IP_PER_DAY, visitor.ipPerDay(), 1, 1_000, visitorForm);
        this.visitorSessionPerDay = limit(VISITOR_SESSION_PER_DAY, visitor.sessionPerDay(), 1, 1_000, visitorForm);
        this.visitorSitePerDay = limit(VISITOR_SITE_PER_DAY, visitor.sitePerDay(), 1, 100_000, visitorForm);
        this.visitorMaxQuestions = limit(VISITOR_MAX_QUESTIONS, visitor.maxQuestions(), 1, 50, visitorForm);
        this.glossary = SettingKey.builder(GLOSSARY_NAME, AiGlossary.TYPE, AiGlossary.of(properties.translation()))
                .group(SettingGroup.AI)
                .access(SettingAccess.permission(GLOSSARY_MENU + ":UPDATE"))
                // 표로 고치는 전용 화면이 있다. 사이트 설정 화면에는 요약과 그 화면으로 가는 링크만 보인다
                .readOnly()
                .screen(GLOSSARY_SCREEN)
                .summary(value -> SettingSummary.of("kasl.settings.key." + GLOSSARY_NAME + ".summary", value.terms()
                        .size(),
                        value.keep()
                                .size()))
                .validator(AiGlossary::problem)
                .build();
    }

    /**
     * 방문자 한도 폼. 방문자 AI를 끈 사이트는 폼 대신 "방문자 AI가 비활성화되어 있습니다"를 보인다.
     *
     * @param visitorEnabled
     *            {@code kasl.ai.visitor-assistant.enabled}
     */
    public static SettingForm visitorLimitsForm(boolean visitorEnabled) {
        SettingForm form = SettingForm.of(VISITOR_LIMITS_FORM_ID, "kasl.settings.form.ai-visitor-limits.title")
                .withHelp("kasl.settings.form.ai-visitor-limits.help");
        return visitorEnabled ? form : form.inactive("kasl.settings.form.ai-visitor-limits.inactive");
    }

    private static SettingKey<Long> limit(String name, long initial, long min, long max, SettingForm form) {
        return SettingKey.builder(name, SettingTypes.LONG, initial)
                .group(SettingGroup.AI)
                .form(form)
                .access(SettingAccess.superAdmin())
                .requiresReason()
                .range(min, max)
                .validator(value -> value < min || value > max ? "kasl.ai.error.limit-range." + min + "-" + max : null)
                .build();
    }

    /** 관리자 한 사람의 하루 요청 수. */
    public SettingKey<Long> adminDailyRequests() {
        return adminDailyRequests;
    }

    /** 관리자 챗봇의 대화 하나의 질문 수. */
    public SettingKey<Long> adminMaxMessages() {
        return adminMaxMessages;
    }

    /** 방문자 한 사람의 분당 질문 수. */
    public SettingKey<Long> visitorPerMinute() {
        return visitorPerMinute;
    }

    /** 방문자 한 사람의 하루 질문 수. */
    public SettingKey<Long> visitorPerDay() {
        return visitorPerDay;
    }

    /** 브라우저 세션 하나의 하루 질문 수. */
    public SettingKey<Long> visitorSessionPerDay() {
        return visitorSessionPerDay;
    }

    /**
     * 사이트 전체(모든 방문자)의 하루 질문 수. 1~100,000이고 0은 없다: "제한 없음"도 "끔"도 값으로 두지 않는다(끄려면 끄기 스위치나 설정 파일의
     * {@code kasl.ai.visitor-assistant.enabled}).
     */
    public SettingKey<Long> visitorSitePerDay() {
        return visitorSitePerDay;
    }

    /** 방문자 대화 하나의 질문 수. */
    public SettingKey<Long> visitorMaxQuestions() {
        return visitorMaxQuestions;
    }

    /** 번역 용어집. */
    public SettingKey<AiGlossary> glossary() {
        return glossary;
    }

    /** 모듈의 모든 설정 키. */
    public List<SettingKey<?>> all() {
        return List.of(PAUSED, ALT_TEXT_IMAGES, adminDailyRequests, adminMaxMessages, visitorPerMinute, visitorPerDay,
                visitorSessionPerDay, visitorSitePerDay, visitorMaxQuestions, glossary);
    }
}
