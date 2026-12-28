package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 관리자 계정의 상태. 잠금은 상태가 아니라 시간이 지나면 풀리는 속성이다.
 */
@ModuleApi
public enum AdminAccountStatus {

    /** 링크를 발급했고 아직 패스키를 등록하지 않았다. 로그인할 수 없다. */
    PENDING,

    /** 쓰는 중. */
    ACTIVE,

    /** 중지. 로그인할 수 없고 세션도 끝난다. */
    DISABLED
}
