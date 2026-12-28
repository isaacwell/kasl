package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.env.Environment;

/**
 * 등록된 비밀 값({@link RequiredSecretProvider})이 모두 있는지 시작할 때 확인한다.
 *
 * <p>
 * 운영 환경에서만 검사한다. 개발 PC와 테스트는 메일이나 캐시 퍼지 같은 외부 연동 없이 뜬다. 오류 문장에는 설정 이름만 넣고 값은 넣지 않는다.
 *
 * <p>
 * 값은 Spring 설정({@link Environment})에서만 읽는다. 어느 출처에서 왔는지(비밀 값 폴더, 사이트가 붙인 외부 비밀 저장소의 설정 출처, 환경 변수)는 가리지 않는다. 그래서 비밀 값
 * 폴더가 없어도 다른 출처가 값을 주면 시작하고, 어느 출처에도 없으면 시작하지 않는다.
 */
public final class RequiredSecrets {

    private RequiredSecrets() {
    }

    /**
     * 없는 비밀 값을 찾는다. 값이 비어 있어도 없는 것으로 본다.
     */
    public static List<RequiredSecret> findMissing(Environment environment, List<RequiredSecret> required) {
        List<RequiredSecret> missing = new ArrayList<>();
        for (RequiredSecret secret : required) {
            String value = environment.getProperty(secret.property());
            if (value == null || value.isBlank()) {
                missing.add(secret);
            }
        }
        return missing;
    }

    /**
     * 운영 환경에서 비밀 값이 하나라도 없으면 예외를 던져 시작을 막는다.
     *
     * @throws IllegalStateException
     *             없는 값이 있을 때
     */
    public static void verify(Environment environment, KaslEnvironment kaslEnvironment, List<RequiredSecret> required) {
        if (kaslEnvironment != KaslEnvironment.PRODUCTION) {
            return;
        }
        List<RequiredSecret> missing = findMissing(environment, required);
        if (missing.isEmpty()) {
            return;
        }
        StringBuilder message = new StringBuilder(
                "운영 환경에 꼭 있어야 하는 비밀 값이 없습니다(비밀 값 폴더 kasl.secrets.dir나 사이트가 붙인 외부 비밀 저장소 등, 그 값을 주는 설정 출처를 확인하세요):");
        for (RequiredSecret secret : missing) {
            message.append("\n  ")
                    .append(secret.property())
                    .append(" - ")
                    .append(secret.purpose());
        }
        throw new IllegalStateException(message.toString());
    }
}
