package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.html.PersonalDataKind;
import dev.isaacwell.kasl.core.ApiException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * AI 모듈의 오류 응답. {@code code}는 화면이 글을 읽지 않고 가르는 고정된 이름이다.
 */
public final class AiExceptions {

    private AiExceptions() {
    }

    /** AI를 지금 쓸 수 없다: 꺼짐, 일시 중지, 켜지 않은 작업, 공급자 장애. 503 {@code ai-unavailable}. */
    public static final class AiUnavailableException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-unavailable";

        private static final long serialVersionUID = 1L;

        private final String reason;

        /**
         * 만든다.
         *
         * @param reason
         *            {@code disabled}, {@code paused}, {@code task-off}, {@code provider-failed}, {@code timeout}
         */
        public AiUnavailableException(String reason) {
            super(HttpStatus.SERVICE_UNAVAILABLE, CODE, "kasl.ai.error.unavailable." + reason);
            this.reason = reason;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("reason", reason);
        }
    }

    /** 한도를 넘었다. 호출하지 않았다. 429 {@code ai-limit-exceeded}. */
    public static final class AiLimitExceededException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-limit-exceeded";

        private static final long serialVersionUID = 1L;

        private final String scope;

        /**
         * 만든다.
         *
         * @param scope
         *            {@code ADMIN_DAILY}(관리자 하루 요청 수), {@code CONVERSATION}(대화 하나의 질문 수·길이), {@code VISITOR_MINUTE},
         *            {@code VISITOR_DAY}, {@code SESSION_DAY}(방문자 한도), {@code SITE_DAY}(사이트 전체 하루 한도)
         */
        public AiLimitExceededException(String scope) {
            super(HttpStatus.TOO_MANY_REQUESTS, CODE, "kasl.ai.error.limit." + scope);
            this.scope = scope;
        }

        /** 넘은 한도의 종류. */
        public String scope() {
            return scope;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("scope", scope);
        }
    }

    /**
     * 그 키의 AI 사용 한도에 닿았다: 공급자가 한도나 과금 문제로 거절했다. 그 키를 쓰는 쪽만 멈추고 다른 쪽은 계속 쓴다. 점검 알림 {@code ai-quota}로도 알린다. 503
     * {@code ai-quota-exceeded}.
     */
    public static final class AiQuotaExceededException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-quota-exceeded";

        private static final long serialVersionUID = 1L;

        private final String key;

        /**
         * 만든다.
         *
         * @param scope
         *            한도에 닿은 키
         */
        public AiQuotaExceededException(AiKeyScope scope) {
            super(HttpStatus.SERVICE_UNAVAILABLE, CODE, "kasl.ai.error.quota");
            this.key = scope.name();
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("key", key);
        }
    }

    /** 공급자가 안전 정책으로 거절했다. 결과를 쓰지 않는다. 422 {@code ai-refused}. */
    public static final class AiRefusedException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-refused";

        private static final long serialVersionUID = 1L;

        public AiRefusedException() {
            super(HttpStatus.UNPROCESSABLE_CONTENT, CODE, "kasl.ai.error.refused");
        }
    }

    /** 응답을 쓸 수 없다: 잘렸거나 형식에 맞지 않는다. 502 {@code ai-invalid-output}. */
    public static final class AiInvalidOutputException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-invalid-output";

        private static final long serialVersionUID = 1L;

        public AiInvalidOutputException() {
            super(HttpStatus.BAD_GATEWAY, CODE, "kasl.ai.error.invalid-output");
        }
    }

    /**
     * 입력에 개인정보로 보이는 값이 있어 보내지 않았다. 422 {@code ai-personal-data}. {@code confirmable}이 참이면 사람이 확인한 뒤
     * {@code personalDataConfirmed: true}로 다시 보낼 수 있다.
     */
    public static final class AiPersonalDataException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-personal-data";

        private static final long serialVersionUID = 1L;

        private final transient List<String> kinds;

        private final boolean confirmable;

        /**
         * 만든다.
         *
         * @param kinds
         *            찾은 종류(값은 담지 않는다)
         */
        public AiPersonalDataException(Collection<PersonalDataKind> kinds) {
            this(kinds, kinds.stream()
                    .noneMatch(PersonalDataKind::neverSent));
        }

        /**
         * 확인해도 보낼 수 없다고 정해 만든다(방문자 AI는 사람이 확인할 수 없으므로 어떤 개인정보든 막는다).
         *
         * @param kinds
         *            찾은 종류
         * @param confirmable
         *            확인하고 다시 보낼 수 있는지
         */
        public AiPersonalDataException(Collection<PersonalDataKind> kinds, boolean confirmable) {
            super(HttpStatus.UNPROCESSABLE_CONTENT, CODE, confirmable
                    ? "kasl.ai.error.personal-data.confirm"
                    : "kasl.ai.error.personal-data.blocked");
            List<String> names = new ArrayList<>();
            for (PersonalDataKind kind : kinds) {
                names.add(kind.name());
            }
            this.kinds = List.copyOf(names);
            this.confirmable = confirmable;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("kinds", kinds, "confirmable", confirmable);
        }
    }

    /**
     * 대화를 이어 쓸 수 없다: 서명이 맞지 않거나(고친 대화, 다른 로그인 세션·방문자 세션의 대화, 서버 비밀 값이 바뀜) 기한이 지났다(오래 쓰지 않음, 날이 바뀐 방문자 대화). 화면은 그 대화를
     * 지우고 새 대화를 시작한다. 410 {@code ai-conversation-expired}.
     */
    public static final class AiConversationExpiredException extends ApiException {

        /** 오류의 이름. */
        public static final String CODE = "ai-conversation-expired";

        private static final long serialVersionUID = 1L;

        public AiConversationExpiredException() {
            super(HttpStatus.GONE, CODE, "kasl.ai.error.conversation-expired");
        }
    }
}
