package dev.isaacwell.kasl.auth.internal;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 관리자 표시 이름 조회. 공개 패키지에 직접 SQL을 두지 않도록 {@code RecorderNames}가 이것을 부른다. */
public final class AdminDisplayNames {

    private AdminDisplayNames() {
    }

    /** 관리자 계정의 표시 이름. 계정이 없으면 null. */
    public static @Nullable String find(JdbcClient jdbcClient, long adminId) {
        return jdbcClient.sql("SELECT display_name FROM kasl.admin_user WHERE id = :id")
                .param("id", adminId)
                .query(String.class)
                .optional()
                .orElse(null);
    }
}
