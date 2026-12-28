package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 관리자 계정 하나의 관리용 모습(계정 관리 화면).
 *
 * @param id
 *            계정 id
 * @param username
 *            아이디
 * @param displayName
 *            표시 이름
 * @param email
 *            보안 알림과 초대를 받는 주소
 * @param emailVerified
 *            이메일을 확인했는지
 * @param roleId
 *            역할 id
 * @param roleName
 *            역할 이름
 * @param superAdmin
 *            최고관리자인지
 * @param status
 *            상태
 * @param lockedUntil
 *            잠금이 풀리는 시각. 잠겨 있지 않으면 {@code null}
 * @param expiresOn
 *            사용 기간의 마지막 날(한국 시간). 없으면 {@code null}
 * @param lastLoginAt
 *            마지막 로그인 시각
 * @param passkeyCount
 *            등록한 패스키 수
 * @param pendingEmail
 *            확인을 기다리는 새 이메일 주소. 없으면 {@code null}
 * @param linkMailStatus
 *            초대·재설정 링크 메일의 발송 결과. 보낸 적이 없으면 {@code null}
 * @param version
 *            낙관적 잠금 버전. 수정 요청에 그대로 돌려보낸다(다르면 409)
 */
@ModuleApi
public record AdminAccount(long id, String username, String displayName, @Nullable String email,
        boolean emailVerified, long roleId, String roleName, boolean superAdmin, AdminAccountStatus status,
        @Nullable Instant lockedUntil, @Nullable LocalDate expiresOn, @Nullable Instant lastLoginAt, int passkeyCount,
        @Nullable String pendingEmail, @Nullable AdminLinkMailStatus linkMailStatus, long version)
        implements
            PersonalDataView {

    /** 열람 기록의 정보주체 참조 종류: 관리자({@code admin:<id>}). */
    public static final String SUBJECT_TYPE = "admin";

    @Override
    public String subjectRef() {
        return SUBJECT_TYPE + ":" + id;
    }
}
