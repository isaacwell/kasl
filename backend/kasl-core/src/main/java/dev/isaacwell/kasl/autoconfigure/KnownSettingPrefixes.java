package dev.isaacwell.kasl.autoconfigure;

import java.util.List;

/**
 * 설정 record로 묶지 않고 읽는 {@code kasl.} 아래 이름의 접두어를 알리는 빈.
 *
 * <p>
 * {@code kasl.} 아래에 설정 record가 모르는 이름이 있으면 앱이 시작하지 않는다. 이름이 설치한 모듈에 따라 정해져 record로 묶을 수 없는 설정(AI 공급자마다의 키와 주소)은 이 빈이 알린
 * 접두어 아래를 검사에서 뺀다. KASL 모듈이 쓰는 자리다. 사이트의 설정은 {@code kasl.} 밖의 자기 접두어에 둔다.
 */
@FunctionalInterface
public interface KnownSettingPrefixes {

    /** 아래에 오는 이름을 검사하지 않을 접두어(예: {@code kasl.ai.openai}). */
    List<String> prefixes();
}
