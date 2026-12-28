package dev.isaacwell.kasl.ai.internal;

/**
 * AI 모듈의 고정된 이름.
 */
public final class AiFeature {

    /** 코어 작업: 요약. */
    public static final String TASK_SUMMARIZE = "summarize";

    /** 코어 작업: 검색용 제목·설명 제안. */
    public static final String TASK_SEO_META = "seo-meta";

    /** 코어 작업: 다듬기. */
    public static final String TASK_POLISH = "polish";

    /** 코어 작업: 초안. */
    public static final String TASK_DRAFT = "draft";

    /** 코어 작업: 콘텐츠 점검(개인정보 노출, 모호한 링크 문구). */
    public static final String TASK_CONTENT_CHECK = "content-check";

    /** 코어 작업: 대체 텍스트 제안. */
    public static final String TASK_ALT_TEXT = "alt-text";

    /** 코어 작업: 번역 초안("번역 만들기"). */
    public static final String TASK_TRANSLATE = "translate";

    /** 감사 기록의 대상 종류. */
    public static final String AUDIT_TARGET = "ai-task";

    /** 설정 이름: 공급자 API 키(비밀 값)의 접두어. {@code kasl.ai.<공급자>.api-key}. */
    public static final String API_KEY_PROPERTY_FORMAT = "kasl.ai.%s.api-key";

    private AiFeature() {
    }
}
