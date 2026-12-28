package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiToolRisk;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 대화 API의 요청과 응답. 요청 본문의 이름은 {@code Request}로 끝낸다(명세의 null 표기 규칙).
 */
public final class AiChatDtos {

    private AiChatDtos() {
    }

    /** 답의 모양. 지금은 꾸밈 없는 글뿐이다(화면이 HTML로 해석하지 않는다). */
    public enum ChatReplyFormat {
        /** 꾸밈 없는 글. */
        TEXT
    }

    /** 답의 특별한 끝맺음. */
    public enum ChatNotice {
        /** 공급자가 거절했다. */
        REFUSED,
        /** 길어서 잘렸다. */
        TRUNCATED,
        /** 도구 호출 한도로 마무리했다. */
        TOOL_LIMIT,
        /** 답을 만들지 못했다. */
        FAILED
    }

    /** 모델이 부른 도구 하나의 결과. */
    public enum ChatToolStatus {
        /** 실행했다. */
        DONE,
        /** 실패했거나 거절됐다. */
        FAILED,
        /** 관리자의 확인을 기다린다. */
        PENDING_CONFIRMATION,
        /** 횟수 한도로 건너뛰었다. */
        SKIPPED
    }

    /** 변경 작업 카드에 내린 결정의 결과. */
    public enum ChatActionOutcome {
        /** 확인해서 실행했다. */
        EXECUTED,
        /** 관리자가 거절했다. */
        REJECTED,
        /** 확인했지만 실행에 실패했다. */
        FAILED
    }

    /** 변경 작업 카드의 상태. */
    public enum ChatActionStatus {
        /** 관리자의 확인을 기다린다. */
        PENDING,
        /** 확인해서 실행했다. */
        EXECUTED,
        /** 관리자가 거절했다. */
        REJECTED,
        /** 확인했지만 실행에 실패했다. */
        FAILED
    }

    /**
     * 관리자 챗봇의 질문.
     *
     * @param state
     *            이어 갈 대화: 앞의 답에 실려 온 서명된 대화 그대로. 없으면 새 대화
     * @param message
     *            질문
     * @param personalDataConfirmed
     *            질문의 전화번호·이메일을 사람이 확인하고 보낸다
     */
    public record ChatRequest(@Nullable @Size(max = AiConversationStates.MAX_TOKEN_CHARS) String state,
            @NotBlank @Size(max = 20_000) String message, @Nullable Boolean personalDataConfirmed) {
    }

    /**
     * 이번 질문에서 모델이 부른 도구 하나.
     *
     * @param status
     *            {@code DONE}(실행함), {@code FAILED}(실패·거절), {@code PENDING_CONFIRMATION}(확인 대기), {@code SKIPPED}(횟수 한도)
     */
    public record ChatToolCall(String tool, String label, ChatToolStatus status) {
    }

    /**
     * 관리자의 확인을 기다리는(또는 끝난) 변경 작업 카드.
     *
     * @param summary
     *            실행할 내용을 설명하는 한 줄
     * @param status
     *            {@code PENDING}, {@code EXECUTED}, {@code REJECTED}, {@code FAILED}
     * @param expiresAt
     *            이 카드를 [실행]할 수 있는 마지막 시각
     */
    public record ChatAction(String id, String tool, String label, String summary, ChatActionStatus status,
            Instant expiresAt) {
    }

    /**
     * 관리자 챗봇의 답.
     *
     * @param reply
     *            답(꾸밈 없는 글. HTML로 해석하지 않는다)
     * @param replyFormat
     *            늘 {@code TEXT}
     * @param aiGenerated
     *            늘 참(화면이 "AI가 답변합니다"를 표시한다)
     * @param notice
     *            특별한 끝맺음: {@code REFUSED}(공급자가 거절), {@code TRUNCATED}(길어서 잘림), {@code TOOL_LIMIT}(도구 호출 한도로 마무리),
     *            {@code FAILED}(답을 만들지 못함). 없으면 {@code null}
     * @param remainingQuestions
     *            이 대화에서 더 물을 수 있는 수
     * @param state
     *            서명된 대화. 화면은 탭 저장소({@code sessionStorage})에 두었다가 다음 질문과 카드 결정에 그대로 보낸다. 로그아웃·세션 만료(401)·탭 닫기 때 지운다
     */
    public record ChatReply(String conversationId, String reply, ChatReplyFormat replyFormat, boolean aiGenerated,
            List<ChatToolCall> toolCalls, List<ChatAction> actions, @Nullable ChatNotice notice, int remainingQuestions,
            String provider, String model, String state) {
    }

    /**
     * 변경 작업 카드에 대한 결정.
     *
     * @param state
     *            그 카드가 든 서명된 대화
     * @param decision
     *            {@code CONFIRM}이나 {@code REJECT}
     */
    public record ActionRequest(@NotBlank @Size(max = AiConversationStates.MAX_TOKEN_CHARS) String state,
            @NotNull @Size(max = 10) String decision) {
    }

    /**
     * 결정의 결과.
     *
     * @param result
     *            실행했다면 도구가 돌려준 글(관리자에게 보이는 글)
     * @param executedAt
     *            실행(또는 거절)한 시각
     * @param state
     *            결정을 담은 서명된 대화(다음 질문에 쓴다)
     */
    public record ActionResult(String id, String tool, ChatActionOutcome status, @Nullable String result,
            @Nullable Instant executedAt, String state) {
    }

    /**
     * 관리자 챗봇의 상태.
     *
     * @param available
     *            지금 쓸 수 있다(AI를 켰고, 일시 중지가 아니고, 챗봇을 켰다)
     * @param enabled
     *            챗봇을 켰다
     * @param tools
     *            이 관리자의 챗봇이 쓸 수 있는 도구
     */
    public record AssistantStatus(boolean available, boolean enabled, List<ToolView> tools, int maxInputChars,
            int maxMessages, int maxToolCalls) {
    }

    /**
     * 도구 하나의 안내.
     *
     * @param risk
     *            {@code READ}나 {@code WRITE}
     */
    public record ToolView(String name, String label, AiToolRisk risk) {
    }

    /**
     * 방문자 AI의 질문.
     *
     * @param state
     *            이어 갈 대화: 앞의 답에 실려 온 서명된 대화 그대로. 없으면 새 대화
     * @param sessionId
     *            브라우저가 만든 임의 값(8~64자, 탭 단위). 세션별 한도에 쓰고 대화가 이 값과 날짜에 묶인다
     * @param message
     *            질문
     * @param locale
     *            대화의 언어(켠 언어). 없으면 기본 언어
     */
    public record VisitorRequest(@Nullable @Size(max = AiConversationStates.MAX_TOKEN_CHARS) String state,
            @NotBlank @Size(min = 8, max = 64) String sessionId, @NotBlank @Size(max = 5_000) String message,
            @Nullable @Size(max = 35) String locale) {
    }

    /**
     * 방문자 AI의 답.
     *
     * @param notice
     *            {@code REFUSED}, {@code TRUNCATED}, {@code TOOL_LIMIT}, {@code FAILED}. 없으면 {@code null}
     * @param remainingQuestions
     *            이 대화에서 더 물을 수 있는 수
     * @param contactPath
     *            사람 연결(문의 양식·연락처)의 경로. 없으면 {@code null}
     * @param state
     *            서명된 대화. 화면은 탭 저장소에 두었다가 다음 질문에 그대로 보낸다
     */
    public record VisitorReply(String conversationId, String reply, ChatReplyFormat replyFormat, boolean aiGenerated,
            @Nullable ChatNotice notice, int remainingQuestions, @Nullable String contactPath, String state) {
    }

    /**
     * 방문자 AI의 상태(공개).
     *
     * @param available
     *            지금 쓸 수 있다
     * @param name
     *            AI의 이름
     * @param nameLocale
     *            이름의 언어. 사이트가 정한 이름은 하나라 기본 언어로 보고, 정하지 않았으면 물은 언어다. 화면이 다른 언어로 보일 때 {@code lang}에 쓴다
     * @param intro
     *            소개 문구(그 언어, 없으면 기본 언어). 없으면 {@code null}
     * @param introLocale
     *            소개 문구의 언어. 소개가 없으면 {@code null}
     * @param aiNotice
     *            "AI가 답변합니다" 표시 문구(그 언어)
     * @param privacyNotice
     *            입력창 옆의 "개인정보를 입력하지 마세요" 안내(그 언어)
     * @param pages
     *            버튼을 켤 페이지의 경로 접두어. 없으면 모든 공개 페이지
     * @param privacyPolicyPending
     *            시행 중인 처리방침이 없어 지금은 질문을 받지 않는지. 참이면 화면은 질문을 입력하는 칸 대신 "준비 중" 안내를 그리고, 서버는 질문을 409
     *            {@code privacy-policy-required}로 거절한다
     */
    public record VisitorStatus(boolean available, String name, String nameLocale, @Nullable String intro,
            @Nullable String introLocale, String aiNotice,
            String privacyNotice, @Nullable String contactPath, int maxInputChars, int maxQuestions,
            @Nullable List<String> pages, boolean privacyPolicyPending) {
    }
}
