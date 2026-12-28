package dev.isaacwell.kasl.repotools.linuxcheck;

import java.util.ArrayList;
import java.util.List;

/**
 * 리눅스 검사 컨테이너 안의 경로. 늘 {@code /}로 시작하고 {@code /}로 나눈 리눅스 경로다. 이 PC의 경로({@link java.nio.file.Path})와 타입이 달라 서로 섞이지 않는다.
 * Windows에서 {@code Path.toString()}은 {@code C:\…}라, 컨테이너에 그대로 넘기는 실수를 컴파일 단계에서 막는다. {@code ..}·{@code .}·빈
 * 세그먼트·{@code \}(systemd 이름의 {@code \xHH}는 받는다)·따옴표는 받지 않는다.
 */
public record BoxPath(String path) {

    public BoxPath {
        if (!path.startsWith("/")) {
            throw new IllegalArgumentException("컨테이너 안의 경로는 /로 시작해야 합니다: " + path);
        }
        if (path.replaceAll("\\\\x[0-9a-f]{2}", "")
                .indexOf('\\') >= 0 || path.indexOf('"') >= 0 || path.indexOf('\'') >= 0 || path.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("컨테이너 안의 경로에 \\·따옴표·줄바꿈을 쓰지 않습니다: " + path);
        }
        if (!path.equals("/")) {
            for (String part : path.substring(1)
                    .split("/", -1)) {
                if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                    throw new IllegalArgumentException("컨테이너 안의 경로에 빈 세그먼트·.·..를 쓰지 않습니다: " + path);
                }
            }
        }
    }

    public static BoxPath of(String path) {
        return new BoxPath(path);
    }

    /** 이 경로 아래의 상대 경로({@code a/b}). 앞뒤의 {@code /}는 떼고 빈 값이면 그대로. */
    public BoxPath resolve(String relative) {
        String trimmed = relative;
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return this;
        }
        return new BoxPath(path.equals("/") ? "/" + trimmed : path + "/" + trimmed);
    }

    /** 위 폴더. 루트면 루트. */
    public BoxPath parent() {
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? new BoxPath("/") : new BoxPath(path.substring(0, slash));
    }

    /** 마지막 세그먼트의 이름. */
    public String name() {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** 이 경로가 {@code other}이거나 그 아래인가. */
    public boolean startsWith(BoxPath other) {
        return path.equals(other.path) || other.path.equals("/") || path.startsWith(other.path + "/");
    }

    /** {@code other}에서 이 경로까지의 상대 경로({@code a/b}). 같으면 빈 문자열. */
    public String relativeTo(BoxPath other) {
        if (!startsWith(other)) {
            throw new IllegalArgumentException(path + "는 " + other.path + " 아래가 아닙니다");
        }
        if (path.equals(other.path)) {
            return "";
        }
        return other.path.equals("/") ? path.substring(1) : path.substring(other.path.length() + 1);
    }

    /** 세그먼트들. */
    public List<String> parts() {
        List<String> parts = new ArrayList<>();
        if (!path.equals("/")) {
            parts.addAll(List.of(path.substring(1)
                    .split("/", -1)));
        }
        return parts;
    }

    @Override
    public String toString() {
        return path;
    }
}
