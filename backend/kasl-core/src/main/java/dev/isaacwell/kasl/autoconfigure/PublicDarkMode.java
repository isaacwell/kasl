package dev.isaacwell.kasl.autoconfigure;

/**
 * 공개 화면의 다크 모드({@code kasl.theme.dark}). 관리자 화면은 이 값과 관계없이 언제나 다크 모드를 제공한다.
 *
 * <p>
 * 프론트 빌드도 같은 값을 쓴다({@code siteConfig.theme.dark}: 대비 검사 범위, 테마 인라인 스크립트). 그래서 환경별 설정으로 바꾸지 않는다.
 */
public enum PublicDarkMode {

    /** 제공하지 않는다(기본). 밝은 테마만 낸다. */
    OFF("off"),

    /** 기기 설정({@code prefers-color-scheme})을 따른다. */
    SYSTEM("system"),

    /** 기기 설정을 따르고, 방문자가 바꾸는 전환 버튼도 둔다. */
    SYSTEM_WITH_TOGGLE("system-with-toggle");

    private final String configValue;

    PublicDarkMode(String configValue) {
        this.configValue = configValue;
    }

    /**
     * yaml과 프론트 설정에 적는 값({@code off}, {@code system}, {@code system-with-toggle}).
     */
    public String configValue() {
        return configValue;
    }

    /**
     * 어두운 테마를 내는지.
     */
    public boolean enabled() {
        return this != OFF;
    }
}
