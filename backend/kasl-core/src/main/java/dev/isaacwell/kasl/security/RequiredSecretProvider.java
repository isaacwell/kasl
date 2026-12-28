package dev.isaacwell.kasl.security;

import java.util.List;

/**
 * 기능이 자기가 쓰는 비밀 값을 등록하는 자리. 빈으로 등록하면 코어가 시작할 때 모아, 운영 환경에서 값이 하나라도 없으면 시작하지 않는다.
 *
 * <p>
 * 비밀 값이 빠진 채 떠서 그 기능을 처음 쓸 때(첫 메일 발송, 첫 캐시 퍼지)에야 실패하는 일을 막는다. 기능을 켠 경우에만 빈을 등록한다(메일을 쓰지 않는 사이트에 SES 키를 요구하지 않게).
 */
@FunctionalInterface
public interface RequiredSecretProvider {

    /**
     * 이 기능이 운영 환경에서 꼭 필요로 하는 비밀 값.
     */
    List<RequiredSecret> requiredSecrets();
}
