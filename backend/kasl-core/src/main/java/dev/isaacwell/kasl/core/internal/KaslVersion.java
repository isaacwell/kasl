package dev.isaacwell.kasl.core.internal;

import org.jspecify.annotations.Nullable;

/**
 * 실행 중인 KASL 코어의 버전.
 */
public final class KaslVersion {

    private KaslVersion() {
    }

    /**
     * jar의 매니페스트에 적힌 버전을 돌려준다. 개발 중(클래스 폴더에서 실행)에는 값이 없다.
     */
    public static @Nullable String current() {
        return KaslVersion.class.getPackage().getImplementationVersion();
    }
}
