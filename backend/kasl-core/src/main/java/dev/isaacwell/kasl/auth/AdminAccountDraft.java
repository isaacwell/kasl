package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 새로 만들 관리자 계정({@link AdminAccounts#invite}).
 *
 * @param username
 *            아이디. 소문자, 숫자, {@code . _ -}로 3~32자. 이메일이 아니다
 * @param displayName
 *            표시 이름
 * @param email
 *            초대와 보안 알림을 받을 주소
 * @param roleId
 *            줄 역할
 * @param expiresOn
 *            사용 기간의 마지막 날(임시 콘텐츠 담당자용). 없으면 {@code null}
 */
@ModuleApi
public record AdminAccountDraft(String username, String displayName, @Nullable String email, long roleId,
        @Nullable LocalDate expiresOn) {
}
