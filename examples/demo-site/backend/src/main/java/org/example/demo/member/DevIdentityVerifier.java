package org.example.demo.member;

import dev.isaacwell.kasl.member.IdentityVerifier;
import dev.isaacwell.kasl.member.VerifiedIdentity;
import java.util.Map;
import java.util.Optional;

/**
 * 개발 환경 전용 테스트용 본인인증 업체 연동. 실제 업체와 통신하지 않는다: 화면의 가짜 인증 창(프론트 {@code src/member/dev-identity.tsx})이 고른 사람을 그대로 결과로 돌려준다.
 * 보호자 동의 화면까지 E2E·접근성 검사를 하려고 둔다.
 *
 * <p>
 * 결과 값은 {@code requestId}(회원 모듈이 넘긴 요청 번호와 같아야 한다)와 {@code person}({@code guardian}: 성인 보호자, {@code minor}: 미성년자)이다.
 * DI는 요청마다 다른 값을 지어낸다(여러 E2E 회원이 같은 사람으로 묶이지 않게). 성명은 돌려주지 않는다.
 *
 * <p>
 * {@link #testOnly()}가 참이라 운영 환경에 등록되면 앱이 시작하지 않는다. 빈은 개발 환경에서 {@link DemoMemberFeature#TEST_IDENTITY}를 켰을 때만
 * 등록한다({@link DemoMemberFeature}, 실제 서버 E2E의 {@code ./kasl-repo test e2e demo}만 켠다).
 */
public final class DevIdentityVerifier implements IdentityVerifier {

    /** 업체의 이름(화면의 {@code identityLabels}와 같은 글자). */
    public static final String PROVIDER = "dev-test";

    /** 성인 보호자를 고른 결과. */
    static final String GUARDIAN = "guardian";

    /** 미성년자를 고른 결과(보호자 동의가 거절되는지 볼 때). */
    static final String MINOR = "minor";

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Map<String, String> startParameters(String requestId) {
        return Map.of("requestId", requestId);
    }

    @Override
    public Optional<VerifiedIdentity> verify(String requestId, Map<String, String> response) {
        String person = response.get("person");
        if (!requestId.equals(response.get("requestId")) || !(GUARDIAN.equals(person) || MINOR.equals(person))) {
            return Optional.empty();
        }
        return Optional.of(new VerifiedIdentity("dev-" + person + "-" + requestId, null, null, GUARDIAN.equals(
                person)));
    }

    @Override
    public boolean testOnly() {
        return true;
    }
}
