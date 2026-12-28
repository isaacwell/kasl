package dev.isaacwell.kasl.member;

import java.util.Map;
import java.util.Optional;

/**
 * 본인인증 업체 연동의 연결 지점 ({@code docs/recipes/modules.md} "본인인증 업체 연동과 만 14세 미만 가입").
 *
 * <p>
 * 업체 연동(NICE 등)은 사이트 안의 독립 패키지({@code integration/…})가 이 인터페이스를 구현해 빈으로 등록한다. 회원 모듈은 결과를 받아 사이트가 고른 항목만 보관하는 일을 한다. 구현은
 * 업체가 돌려준 값을 <b>서버에서 복호화하고 검증</b>한다: 브라우저가 보낸 이름·생년월일 같은 값을 그대로 믿지 않는다.
 *
 * <p>
 * <b>요청 번호</b>: 인증은 회원 모듈이 만든 요청 번호로 시작한다. 모듈은 그 번호를 시작한 회원과 세션에 묶어 두었다가(일회용, 짧은 기한) 결과를 받을 때 {@link #verify}에 넘긴다. 구현은
 * <b>업체의 결과 안에 든 요청 번호가 넘겨받은 번호와 같은지 반드시 대조</b>한다: 대조하지 않으면 다른 사람이 받은 결과나 예전에 쓴 결과를 가져와 자기 계정에 붙일 수 있다. 업체에 요청 번호를 실어
 * 보내는 방법(요청 값의 한 칸)은 업체마다 다르고 {@link #startParameters}가 만든다.
 */
public interface IdentityVerifier {

    /**
     * 업체의 이름(요청의 {@code provider}). 소문자로 시작하고 소문자, 숫자, 붙임표만 쓴다.
     */
    String provider();

    /**
     * 인증을 시작할 때 화면이 업체의 인증 창을 띄우는 데 쓸 값(암호화한 요청 값 등)을 만든다. 요청 번호를 업체에 보내는 요청에 넣어, 업체가 결과에 그 번호를 그대로 돌려주게 한다. 비밀 값은 넣지
     * 않는다(화면으로 나간다).
     *
     * @param requestId
     *            회원 모듈이 이 인증에 붙인 요청 번호(URL에 넣을 수 있는 글자 43자)
     * @return 화면에 줄 값(이름 → 값). 화면에 줄 것이 없으면 빈 맵
     */
    default Map<String, String> startParameters(String requestId) {
        return Map.of();
    }

    /**
     * 업체가 인증을 마치고 돌려준 값(화면이 그대로 전달한 암호화된 결과)을 검증해 푼다.
     *
     * @param requestId
     *            이 회원이 이 세션에서 시작한 인증의 요청 번호. 결과 안의 요청 번호와 다르면 빈 값을 돌려줘야 한다
     * @param response
     *            업체의 결과 값(이름 → 값). 모양은 업체마다 다르다
     * @return 검증한 결과. 위조됐거나, 만료됐거나, 읽을 수 없거나, 요청 번호가 다르면 빈 값
     */
    Optional<VerifiedIdentity> verify(String requestId, Map<String, String> response);

    /**
     * 테스트·개발 전용 구현인지. 참이면 운영 환경({@code kasl.environment=production})에서 앱이 시작하지 않는다. 실제 업체와 통신하지 않고 결과를 지어내는 구현(데모의 테스트용
     * 인증기 등)은 참을 돌려준다.
     *
     * <p>
     * 기본 구현은 거짓이다.
     */
    default boolean testOnly() {
        return false;
    }
}
