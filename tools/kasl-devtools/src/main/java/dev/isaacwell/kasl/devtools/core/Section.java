package dev.isaacwell.kasl.devtools.core;

/** {@code ./kasl help}의 구역. 목록에 찍는 차례대로 둔다. */
public enum Section {

    BUILD_TEST("빌드와 테스트"),

    RUN("실행"),

    CHECK("검사"),

    SITE("사이트 관리"),

    RELEASE("릴리스"),

    OPS("운영자 PC(권장 인프라)"),

    REPO("KASL 저장소 관리");

    private final String title;

    Section(String title) {
        this.title = title;
    }

    /** 목록에 찍는 구역 제목. */
    public String title() {
        return title;
    }
}
