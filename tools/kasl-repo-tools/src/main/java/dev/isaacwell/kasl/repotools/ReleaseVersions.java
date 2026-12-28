package dev.isaacwell.kasl.repotools;

import java.util.regex.Pattern;

/**
 * 릴리스 버전 번호의 형식. 버전은 늘 세 자리({@code x.y.z}, 예: {@code 0.1.0})다. 두 자리({@code 0.1})를 받으면 같은 릴리스가 두 이름으로 갈라진다. 버전을 받는
 * 명령({@code release freeze})과 버전이 이름에 드는 파일(업그레이드 기준선, 템플릿 지문 줄, 업그레이드 안내, 릴리스 태그)이 모두 이 형식을 쓴다.
 */
public final class ReleaseVersions {

    /** 세 자리 버전({@code x.y.z}). */
    public static final Pattern VERSION = Pattern.compile("^[0-9]+\\.[0-9]+\\.[0-9]+$");

    /** 사용법과 알림에 쓰는 예. */
    public static final String EXAMPLE = "0.1.0";

    private ReleaseVersions() {
    }

    /** 세 자리 버전인가. */
    public static boolean valid(String version) {
        return VERSION.matcher(version)
                .matches();
    }

    /** 패치 릴리스({@code x.y.z}에서 z가 0이 아님)인가. 세 자리 버전에만 쓴다. */
    public static boolean patch(String version) {
        if (!valid(version)) {
            throw new IllegalArgumentException("세 자리 버전이 아닙니다: " + version);
        }
        return version.substring(version.lastIndexOf('.') + 1)
                .chars()
                .anyMatch(c -> c != '0');
    }
}
