package dev.isaacwell.kasl.ai.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * AI 관리자 API의 요청과 응답. 타입의 단순 이름은 다른 모듈과 겹치지 않게 {@code Ai}로 시작한다.
 */
public final class AiDtos {

    /** 작업 결과의 모양. */
    public enum AiTaskOutput {
        /** 꾸밈 없는 글. */
        TEXT,
        /** 정화된 HTML. */
        HTML,
        /** 구조화 출력. */
        JSON
    }

    private AiDtos() {
    }

    /**
     * AI의 상태와 이 관리자가 쓸 수 있는 작업.
     *
     * @param enabled
     *            사이트가 AI를 켰는지({@code kasl.ai.enabled})
     * @param paused
     *            끄기 스위치로 멈춰 둔 상태인지
     * @param available
     *            지금 부를 수 있는지(켰고 멈추지 않았다)
     * @param provider
     *            공급자의 이름. 켜지 않았으면 {@code null}
     * @param tasks
     *            이 관리자가 지금 부를 수 있는 작업
     * @param limit
     *            이 관리자의 하루 한도
     * @param visitorBlockedByPrivacy
     *            방문자 AI를 켰는데 그것을 다루는 개인정보 처리방침이 시행 중이 아니라 방문자의 질문을 받지 않고 있는지
     */
    public record AiStatusView(boolean enabled, boolean paused, boolean available, @Nullable String provider,
            List<AiTaskView> tasks, AiAdminLimitView limit, boolean visitorBlockedByPrivacy) {
    }

    /**
     * 작업 하나.
     *
     * @param key
     *            이름
     * @param label
     *            화면에 보일 이름
     * @param inputs
     *            받는 입력의 이름(첫 번째는 필수)
     * @param output
     *            결과의 모양: {@code TEXT}(꾸밈 없는 글), {@code HTML}(정화된 HTML), {@code JSON}(구조화 출력)
     * @param htmlFields
     *            구조화 출력에서 HTML인 항목. 그 밖의 글은 글자로만 보인다
     * @param maxInputChars
     *            입력 글자 수의 상한
     * @param runnable
     *            범용 실행 API로 부를 수 있는지. 거짓이면 전용 API가 있다(대체 텍스트, 번역 초안)
     * @param editTarget
     *            편집 화면의 작업: 요청에 그 화면의 글({@code target})을 실어야 하고, 그 글을 편집할 권한이 있어야 한다
     */
    public record AiTaskView(String key, String label, List<String> inputs, AiTaskOutput output,
            List<String> htmlFields, int maxInputChars, boolean runnable, boolean editTarget) {
    }

    /**
     * 편집 화면이 다루는 글. 만들기 화면이면 {@code id}가 없다(그 메뉴의 {@code CREATE}), 고치기 화면이면 있다({@code UPDATE}).
     *
     * @param menu
     *            그 글을 다루는 관리자 메뉴의 키(편집 화면이 저장할 때 쓰는 권한의 메뉴)
     * @param id
     *            고치는 글의 id
     */
    public record AiTargetRequest(@NotBlank @Size(max = 50) String menu, @Nullable @Min(1) Long id) {
    }

    /**
     * 관리자 한 사람의 하루 한도.
     *
     * @param dailyLimit
     *            하루 요청 수 상한
     * @param usedToday
     *            오늘(한국 시간) 쓴 수
     */
    public record AiAdminLimitView(int dailyLimit, int usedToday) {
    }

    /**
     * 작업 실행 요청.
     *
     * @param input
     *            입력(이름 → 글)
     * @param personalDataConfirmed
     *            입력의 전화번호·이메일을 확인하고 보내기로 했는지
     * @param target
     *            편집 화면의 작업({@code editTarget}이 참인 작업)이면 그 화면의 글
     */
    public record AiTaskRunRequest(@NotNull Map<String, @NotNull @Size(max = 100_000) String> input,
            @Nullable Boolean personalDataConfirmed, @Nullable @Valid AiTargetRequest target) {
    }

    /**
     * 번역 초안 요청.
     *
     * @param locale
     *            번역할 언어(켠 언어, 원문과 다른 언어)
     * @param personalDataConfirmed
     *            원문의 전화번호·이메일을 확인하고 보내기로 했는지
     */
    public record AiTranslationRequest(@NotNull @Size(max = 35) String locale,
            @Nullable Boolean personalDataConfirmed) {
    }

    /**
     * 작업의 결과. 제안이다: 서버는 아무것도 저장하지 않았다.
     *
     * @param task
     *            작업
     * @param promptVersion
     *            프롬프트 버전
     * @param text
     *            글로 답하는 작업의 결과
     * @param data
     *            구조화 출력
     * @param aiGenerated
     *            AI가 만든 결과라는 표시(늘 참). 화면이 "AI가 만든 제안"으로 알린다
     * @param provider
     *            공급자
     * @param model
     *            모델
     * @param maskedPersonalData
     *            보내기 전에 가린 개인정보의 종류
     * @param confirmedPersonalData
     *            확인하고 보낸 개인정보의 종류
     */
    public record AiTaskRunView(String task, String promptVersion, @Nullable String text,
            @Nullable Map<String, Object> data, boolean aiGenerated, String provider, String model,
            List<String> maskedPersonalData, List<String> confirmedPersonalData) {
    }

    /**
     * 대체 텍스트 제안 요청.
     *
     * @param fileId
     *            이미지 파일
     * @param context
     *            이미지가 쓰일 글의 정보(제목 등)
     * @param personalDataConfirmed
     *            {@code context}의 전화번호·이메일을 확인하고 보내기로 했는지
     * @param target
     *            이미지를 쓰는 편집 화면의 글. 그 글을 편집할 권한이 있어야 한다
     * @param imageSendConfirmed
     *            "이 이미지가 AI 공급자에게 전송됩니다"를 사람이 이번에 확인했다. 참이 아니면 보내지 않는다
     */
    public record AiAltTextRequest(@NotBlank @Size(max = 64) String fileId, @Nullable @Size(max = 2000) String context,
            @Nullable Boolean personalDataConfirmed, @Nullable @Valid AiTargetRequest target,
            @Nullable Boolean imageSendConfirmed) {
    }

    /**
     * 대체 텍스트 후보. 저장되지 않았다: 관리자가 확인하고 고쳐서 저장한다.
     *
     * @param fileId
     *            이미지 파일
     * @param alt
     *            대체 텍스트 후보
     * @param longDescription
     *            도표·조직도의 설명 후보. 화면은 이미지 속 글자와 이어 한 글로 보인다(없으면 빈 글)
     * @param imageText
     *            이미지 안의 글자(없으면 빈 글)
     * @param uncertain
     *            AI가 확신하지 못한다. 화면이 "설명 요청"을 권한다
     * @param aiGenerated
     *            AI가 만든 결과라는 표시(늘 참)
     * @param provider
     *            공급자
     * @param model
     *            모델
     */
    public record AiAltTextView(String fileId, String alt, String longDescription, String imageText,
            boolean uncertain, boolean aiGenerated, String provider, String model) {
    }

    /**
     * 그 달의 사용량: 요청 수와 토큰 수. 금액은 세지 않는다(공급자 쪽에서 본다).
     *
     * @param month
     *            달({@code YYYY-MM}, 한국 시간)
     * @param requests
     *            요청 수
     * @param inputTokens
     *            입력 토큰의 합
     * @param outputTokens
     *            출력 토큰의 합
     * @param tasks
     *            작업별 사용량(관리자 챗봇·방문자 AI는 {@code admin-assistant}·{@code visitor-assistant} 줄이다)
     * @param events
     *            관리자 챗봇·방문자 AI의 사건 횟수(통계만, 대화 내용은 저장하지 않는다). 없으면 빈 목록
     * @param quota
     *            공급자의 사용 한도에 닿아 멈춘 키(최근 하루). 없으면 빈 목록
     */
    public record AiUsageView(String month, long requests, long inputTokens, long outputTokens,
            List<AiTaskUsageView> tasks, List<AiEventView> events, List<AiQuotaView> quota) {
    }

    /**
     * 공급자의 사용 한도에 닿은 키.
     *
     * @param key
     *            {@code ADMIN}이나 {@code VISITOR}
     * @param since
     *            한도 거절을 받은 시각
     */
    public record AiQuotaView(String key, Instant since) {
    }

    /**
     * 대화 프로필의 사건 횟수.
     *
     * @param profile
     *            {@code ADMIN_ASSISTANT}나 {@code VISITOR_ASSISTANT}
     * @param event
     *            {@code QUESTION}, {@code LIMIT_VISITOR}, {@code LIMIT_CONVERSATION}, {@code LIMIT_SITE},
     *            {@code PERSONAL_DATA}, {@code REFUSED}, {@code QUOTA}, {@code OFF}
     * @param hits
     *            횟수
     */
    public record AiEventView(String profile, String event, long hits) {
    }

    /**
     * 작업 하나의 사용량.
     *
     * @param task
     *            작업
     * @param label
     *            화면에 보일 이름
     * @param requests
     *            요청 수
     * @param failures
     *            결과를 쓰지 못한 요청 수
     * @param inputTokens
     *            입력 토큰
     * @param outputTokens
     *            출력 토큰
     */
    public record AiTaskUsageView(String task, String label, long requests, long failures, long inputTokens,
            long outputTokens) {
    }

    /**
     * 번역 용어집.
     *
     * @param terms
     *            낱말 쌍(원문 → 언어별 번역)
     * @param keep
     *            번역하지 않을 말
     * @param locales
     *            번역 칸을 둘 언어(켠 언어 가운데 기본 언어를 뺀 것)
     * @param canUpdate
     *            이 관리자가 고칠 수 있다(용어집 메뉴의 {@code UPDATE})
     * @param version
     *            저장된 값의 버전. 고칠 때 그대로 보낸다(그 사이에 바뀌었으면 409). 저장한 적이 없으면 {@code null}
     */
    public record AiGlossaryView(List<AiGlossaryTermView> terms, List<String> keep, List<String> locales,
            boolean canUpdate, @Nullable Long version) {
    }

    /**
     * 용어집의 낱말 쌍 하나.
     *
     * @param term
     *            원문의 말
     * @param translations
     *            언어별 번역
     */
    public record AiGlossaryTermView(@NotBlank @Size(max = 100) String term,
            @NotNull Map<String, @NotNull @Size(max = 100) String> translations) {
    }

    /**
     * 용어집 고치기.
     *
     * @param terms
     *            낱말 쌍
     * @param keep
     *            번역하지 않을 말
     * @param version
     *            읽었던 버전. 확인하지 않으려면 비운다
     */
    public record AiGlossaryUpdateRequest(@NotNull @Size(max = 300) List<@NotNull @Valid AiGlossaryTermView> terms,
            @NotNull @Size(max = 100) List<@NotNull @Size(max = 100) String> keep, @Nullable Long version) {
    }
}
