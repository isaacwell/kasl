package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * privacy 영역의 입력 검사 도우미. 오류의 메시지 키는 {@code kasl.privacy.error.<칸>}이다.
 */
@ModuleApi
public final class PrivacyInputs {

    private PrivacyInputs() {
    }

    /** 앞뒤 공백을 뺀 글. 비었거나 길면 400이다. */
    public static String requireText(@Nullable String value, String field, int max) {
        if (value == null || value.isBlank()) {
            throw InvalidInputException.of(field, "kasl.privacy.error." + field);
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw InvalidInputException.of(field, "kasl.privacy.error." + field);
        }
        return stripped;
    }

    /** 비었으면 {@code null}, 아니면 {@link #requireText}. */
    public static @Nullable String optionalText(@Nullable String value, String field, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireText(value, field, max);
    }

    /** 꼭 있고 오늘이거나 그 전인 날짜. */
    public static LocalDate requirePastDate(@Nullable LocalDate value, String field, LocalDate today) {
        if (value == null || value.isAfter(today)) {
            throw InvalidInputException.of(field, "kasl.privacy.error." + field);
        }
        return value;
    }

    /** 꼭 있는 값. */
    public static <T> T require(@Nullable T value, String field) {
        if (value == null) {
            throw InvalidInputException.of(field, "kasl.privacy.error." + field);
        }
        return value;
    }

    /** 관리자이면 그 id. */
    public static @Nullable Long adminId(AuditActor actor) {
        return actor.type() == AuditActorType.ADMIN ? actor.id() : null;
    }

}
