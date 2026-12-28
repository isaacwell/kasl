package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 감사 로그에 남길 기록 하나. {@link #builder(AuditActionType)}로 만든다.
 *
 * <pre>
 * auditLog.record(AuditEntry.builder(NoticeAuditAction.PUBLISH)
 *         .target("notice", notice.getId(), notice.getTitle())
 *         .detail("from", "DRAFT")
 *         .detail("to", "PUBLISHED")
 *         .build());
 * </pre>
 *
 * <p>
 * 행위자·경로·IP·User-Agent는 적지 않으면 {@link AuditContextProvider}의 값이 들어간다. 로그인 전의 실패 기록처럼 행위자가 따로 있을 때만 {@code actor}를 직접
 * 적는다. IP와 User-Agent는 관리자가 한 일에만 저장된다(예외는 {@link AuditActionType#keepsClientInfoOfNonAdmins()}).
 *
 * <p>
 * {@code detail}에는 비밀 값(토큰, 비밀번호, 링크)과 회원·비회원의 IP 주소를 넣지 않는다. 감사 로그는 3년 동안 남고 서버 밖으로 내보낸다.
 *
 * @param action
 *            작업 종류
 * @param actor
 *            행위자. {@code null}이면 지금의 행위자
 * @param channel
 *            경로. {@code null}이면 지금의 경로
 * @param targetType
 *            대상의 종류(예: {@code notice}, {@code admin}, {@code setting})
 * @param targetId
 *            대상의 id
 * @param targetLabel
 *            기록 시점의 대상 표시 이름. 대상이 나중에 지워져도 무엇이었는지 남는다
 * @param subjectRef
 *            처리한 정보주체의 참조. 개인정보를 다루지 않는 작업이면 {@code null}
 * @param detail
 *            작업별 상세. JSON으로 저장한다
 */
public record AuditEntry(AuditActionType action, @Nullable AuditActor actor, @Nullable AuditChannel channel,
        @Nullable String targetType, @Nullable String targetId, @Nullable String targetLabel,
        @Nullable String subjectRef, Map<String, @Nullable Object> detail) {

    /**
     * 상세를 고칠 수 없게 복사한다.
     */
    public AuditEntry {
        detail = Collections.unmodifiableMap(new LinkedHashMap<>(detail));
    }

    /**
     * 기록을 만들기 시작한다.
     */
    public static Builder builder(AuditActionType action) {
        return new Builder(action);
    }

    /**
     * {@link AuditEntry}를 만든다.
     */
    public static final class Builder {

        private final AuditActionType action;

        private @Nullable AuditActor actor;

        private @Nullable AuditChannel channel;

        private @Nullable String targetType;

        private @Nullable String targetId;

        private @Nullable String targetLabel;

        private @Nullable String subjectRef;

        private final Map<String, @Nullable Object> detail = new LinkedHashMap<>();

        private Builder(AuditActionType action) {
            this.action = action;
        }

        /**
         * 행위자를 직접 정한다. 적지 않으면 지금의 행위자다.
         */
        public Builder actor(AuditActor actor) {
            this.actor = actor;
            return this;
        }

        /**
         * 경로를 직접 정한다. 적지 않으면 지금의 경로다.
         */
        public Builder channel(AuditChannel channel) {
            this.channel = channel;
            return this;
        }

        /**
         * 대상을 정한다.
         */
        public Builder target(String type, @Nullable Object id, @Nullable String label) {
            this.targetType = type;
            this.targetId = id == null ? null : id.toString();
            this.targetLabel = label;
            return this;
        }

        /**
         * 표시 이름 없이 대상을 정한다.
         */
        public Builder target(String type, @Nullable Object id) {
            return target(type, id, null);
        }

        /**
         * 처리한 정보주체의 참조를 정한다.
         */
        public Builder subjectRef(@Nullable String subjectRef) {
            this.subjectRef = subjectRef;
            return this;
        }

        /**
         * 상세 항목 하나를 더한다. 값은 JSON으로 바꿀 수 있는 것(문자열, 숫자, 불리언, {@code List}, {@code Map}, {@code null})이어야 한다.
         */
        public Builder detail(String key, @Nullable Object value) {
            this.detail.put(key, value);
            return this;
        }

        /**
         * 기록을 만든다.
         */
        public AuditEntry build() {
            return new AuditEntry(action, actor, channel, targetType, targetId, targetLabel, subjectRef, detail);
        }
    }
}
