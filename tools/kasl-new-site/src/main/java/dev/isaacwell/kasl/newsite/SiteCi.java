package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * 사이트 저장소의 CI를 어디서 돌리나: 질문 {@link SiteQuestions#CI}의 값이고 사이트의 {@code gradle.properties}에 {@value #PROPERTY}로 적는다.
 *
 * <p>
 * 값마다 CI 워크플로 파일(KASL이 관리하는 파일)이 다르다. {@link SiteGenerator}는 고른 곳의 파일만 만든다. {@code ./kasl upgrade}는 고른 곳의 파일을 맞추고 다른 곳의
 * KASL이 관리하는 파일(첫 줄에 표시가 있는 것)을 지운다. KASL이 관리하는 파일의 범위는 폴더가 아니라 정확한 파일이다: {@code .github/}는 사이트가 자기 파일(이슈 양식, 다른 워크플로)을
 * 두는 폴더다.
 */
public enum SiteCi {

    /** GitHub Actions(GitHub이 제공하는 ubuntu 러너). */
    GITHUB("github"),
    /** Forgejo Actions(직접 운영하는 러너). */
    FORGEJO("forgejo"),
    /** KASL이 CI 파일을 만들지 않는다(CI가 없거나 사이트가 직접 만든다). */
    NONE("none");

    /** 사이트의 {@code gradle.properties}에 적는 이름. */
    public static final String PROPERTY = "kaslCi";

    private final String value;

    SiteCi(String value) {
        this.value = value;
    }

    /** 질문과 {@code gradle.properties}에 쓰는 값. */
    public String value() {
        return value;
    }

    /** 이 값의 KASL이 관리하는 CI 파일(사이트 루트에 대한 경로). */
    public List<String> managedPaths() {
        return switch (this) {
            case GITHUB -> List.of(".github/workflows/ci.yml");
            case FORGEJO -> List.of(".forgejo/workflows/ci.yml", ".forgejo/actionlint.yaml");
            case NONE -> List.of();
        };
    }

    /** 모든 값의 KASL이 관리하는 CI 파일. */
    public static List<String> allManagedPaths() {
        List<String> all = new ArrayList<>();
        for (SiteCi ci : values()) {
            all.addAll(ci.managedPaths());
        }
        return List.copyOf(all);
    }

    /** 받는 값(질문의 순서). */
    public static List<String> names() {
        List<String> names = new ArrayList<>();
        for (SiteCi ci : values()) {
            names.add(ci.value);
        }
        return List.copyOf(names);
    }

    /** 값으로 찾는다. 모르는 값이나 null이면 null. 대소문자를 가린다. */
    public static @Nullable SiteCi of(@Nullable String value) {
        if (value == null) {
            return null;
        }
        for (SiteCi ci : values()) {
            if (ci.value.equals(value)) {
                return ci;
            }
        }
        return null;
    }

    /** 다른 값을 고른 사이트에는 두지 않는 KASL이 관리하는 CI 파일인가(이 값의 파일이 아니면서 어느 값의 파일인가). */
    public boolean otherCiPath(String path) {
        return !managedPaths().contains(path) && allManagedPaths().contains(path);
    }

    /** 사람에게 보일 이름. */
    public String label() {
        return switch (this) {
            case GITHUB -> "GitHub Actions";
            case FORGEJO -> "Forgejo Actions";
            case NONE -> "CI 없음";
        };
    }
}
