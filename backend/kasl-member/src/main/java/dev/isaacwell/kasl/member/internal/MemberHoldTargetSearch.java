package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 보류 등록 화면에서 회원을 닉네임(일부)·이메일(주소 전체, 대소문자 무시)·번호로 찾는다. 닉네임, 가입일, 상태와 가린 이메일을 보인다: 문서에 적힌 주소를 그대로 입력하면 한 명이 나오므로 주소를 다 보일
 * 까닭이 없다(개인정보 보호법 제3조 ①).
 */
public final class MemberHoldTargetSearch {

    private MemberHoldTargetSearch() {
    }

    /** 회원을 찾는 방법. */
    public static RetentionHoldTargetSearch create(JdbcClient jdbcClient) {
        return RetentionHoldTargetSearch.sql(jdbcClient,
                """
                        SELECT id, nickname AS label, created_at AS date, 'kasl.member.data-subject.status.' || status AS status,
                               email
                          FROM kasl.member
                         WHERE nickname ILIKE :pattern ESCAPE '\\' OR lower(email) = lower(:exact) OR id = :id
                        """);
    }
}
