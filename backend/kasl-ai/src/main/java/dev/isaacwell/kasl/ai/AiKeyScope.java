package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Locale;

/**
 * 공급자 API 키의 쓰임. 키를 쓰는 쪽마다 따로 등록한다: 공급자 쪽(키별 프로젝트·작업 공간)에 금액 한도와 알림을 맡기고, 한 쪽이 한도에 닿아도 다른 쪽은 계속 쓴다.
 *
 * <p>
 * 설정 이름은 {@code kasl.ai.<공급자>.api-key.<쓰임>}이다(예: {@code kasl.ai.anthropic.api-key.admin}). 운영 환경에서는 Podman secret으로
 * 넣는다.
 */
@ModuleApi
public enum AiKeyScope {

    /** 관리자 기능: 작성 보조, 대체 텍스트, 번역 초안, 관리자 챗봇. AI를 켜면 꼭 있어야 한다. */
    ADMIN,

    /** 회원(로그인)용 AI 기능. 아직 그 기능이 없어 자리만 둔다. */
    MEMBER,

    /** 방문자(비로그인) AI. 방문자 AI를 켜면 꼭 있어야 하고 관리자 키와 달라야 한다. */
    VISITOR;

    /** 설정 이름의 끝(소문자). */
    public String suffix() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 그 공급자의 이 키의 설정 이름. */
    public String property(String provider) {
        return "kasl.ai." + provider + ".api-key." + suffix();
    }
}
