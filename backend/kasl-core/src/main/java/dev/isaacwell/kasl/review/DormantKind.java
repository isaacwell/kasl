package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 장기 미사용 안내에 계정이 나온 이유.
 */
@ModuleApi
public enum DormantKind {

    /** 마지막 로그인(로그인한 적이 없으면 설정을 마친 때) 뒤로 안내 기간이 지났다. */
    DORMANT,

    /** 초대·재설정 링크가 만료됐는데 설정을 마치지 않았다. */
    SETUP_EXPIRED
}
