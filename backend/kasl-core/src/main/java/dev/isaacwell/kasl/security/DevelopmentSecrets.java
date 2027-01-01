package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.security.internal.RequiredSecrets;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.jspecify.annotations.Nullable;

/**
 * 개발용 비밀 값을 운영 환경에서 막는다.
 *
 * <p>
 * 페퍼, 본인인증 DI의 HMAC 키, 서버의 마스터 키, 서명된 임시 주소의 키는 개발 PC와 테스트에서 설정이 없을 때 코드에 적은 개발용 값을 쓴다. 이 값은 공개 저장소의 코드에 있으므로 누구나 안다.
 * 운영 환경에서 설정이 없으면 기능마다 시작을 막고({@link RequiredSecrets}와 각 기능의 검사), 설정에 개발용 값을 그대로 옮겨 적었으면 여기서 막는다.
 *
 * <p>
 * 비교는 두 값의 SHA-256 요약을 {@link MessageDigest#isEqual}로 비교한다: 걸리는 시간이 값의 내용이나 길이에 따라 달라지지 않는다. 오류 문장에는 설정 이름만 넣고 값은 넣지
 * 않는다.
 */
@ModuleApi
public final class DevelopmentSecrets {

    private DevelopmentSecrets() {
    }

    /**
     * 운영 환경에서 설정값이 개발용 값과 같으면 시작을 막는다. 개발 환경이거나 설정이 없으면 아무것도 하지 않는다(설정이 없을 때의 처리는 부르는 쪽이 한다).
     *
     * @param environment
     *            실행 환경
     * @param property
     *            설정 이름. 오류 문장에 들어간다
     * @param configured
     *            설정값. 없으면 {@code null}
     * @param developmentValue
     *            코드에 적은 개발용 값
     * @throws IllegalStateException
     *             운영 환경에서 설정값이 개발용 값과 같을 때
     */
    public static void rejectInProduction(KaslEnvironment environment, String property, @Nullable String configured,
            String developmentValue) {
        if (environment != KaslEnvironment.PRODUCTION || configured == null) {
            return;
        }
        if (sameValue(configured, developmentValue)) {
            throw new IllegalStateException(property + "에 코드에 작성된 개발용 값이 들어 있습니다. 이 값은 누구나 알 수 있으므로 운영 환경에서는 "
                    + "새로 만든 무작위 값을 비밀 값 보관소에 저장하세요(비밀 값 폴더 kasl.secrets.dir 등)");
        }
    }

    /** 두 글을 걸리는 시간이 내용·길이에 따라 달라지지 않게 비교한다. */
    static boolean sameValue(String left, String right) {
        return MessageDigest.isEqual(sha256(left), sha256(right));
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }
}
