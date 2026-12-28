package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 자동 삭제 보류 화면의 안내가 기대는 사이트의 운영 주체. 사이트의 법적 프로필(운영 주체: 영리, 비영리)을 아는 쪽이 이 빈을 등록한다. 등록하지 않으면 {@link #unknown()}이다: 화면은
 * 경우마다 다른 안내를 <b>모두</b> 보인다. 공공기관은 KASL의 지원 대상이 아니어서 운영 주체가 따로 없다.
 *
 * <ul>
 * <li>열람 요구가 왔을 때(시행령 제41조 ④의 10일): 영리이고 보전요청(형사소송법 제215조의2 ⑧의 비밀유지)이면 보류 부분만 제한하고(제35조 ④ 1호, 시행령 제42조 ①), 그 밖이면 감출 근거가
 * 없다.
 * <li>보전요청을 받을 수 있는지: 형사소송법 제215조의2의 요청 상대는 정보통신서비스 제공자(정보통신망법 제2조 ① 3호: 전기통신사업자와 <b>영리를 목적으로</b> 정보를 제공·매개하는 자)다. 영리가
 * 아니면 그럴 수 있다는 경고를 보인다.
 * <li>근거가 "기타"인 보류의 근거 법령: 늘 선택 입력이다.
 * </ul>
 */
@FunctionalInterface
@ModuleApi
public interface RetentionSiteProfile {

    /**
     * 사이트의 운영 주체.
     */
    OperatorKind operatorKind();

    /**
     * 운영 주체를 모르는 프로필(기본값).
     */
    static RetentionSiteProfile unknown() {
        return () -> OperatorKind.UNKNOWN;
    }

    /**
     * 운영 주체.
     */
    enum OperatorKind {

        /** 영리 법인·개인사업자. 정보통신서비스 제공자일 수 있다. */
        COMMERCIAL,

        /** 비영리 단체·법인(종교단체 포함). */
        NON_PROFIT,

        /** 모른다(사이트의 법적 프로필이 아직 없다). 경우마다 다른 안내를 모두 보인다. */
        UNKNOWN;

        /**
         * 형사소송법 제215조의2의 보전요청 대상이 아닐 수 있는지(영리가 아니거나 모른다).
         */
        public boolean mayNotReceivePreservationRequest() {
            return this != COMMERCIAL;
        }
    }
}
