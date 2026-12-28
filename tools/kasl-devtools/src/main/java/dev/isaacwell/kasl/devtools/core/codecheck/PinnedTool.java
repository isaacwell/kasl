package dev.isaacwell.kasl.devtools.core.codecheck;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * 버전을 고정한 검사 도구 하나.
 *
 * @param name
 *            도구 이름(출력과 컨테이너 이름에 쓴다)
 * @param executable
 *            이 PC에 깔린 실행 파일의 이름
 * @param versionArgs
 *            버전을 찍는 인자
 * @param version
 *            고정한 버전(앞의 {@code v}는 뗀다). 깔린 도구의 버전 출력에 이 글이 한 낱말로 있어야 같은 버전이다
 * @param image
 *            고정 이미지(다이제스트로 고른 것). 없으면 PyPI로만 받는다
 * @param imageCommand
 *            이미지 안에서 도구를 부르는 앞부분(이미지에 진입점이 있으면 비어 있다)
 * @param pypiPackage
 *            PyPI의 {@code 패키지==버전}. 없으면 PyPI로 받지 않는다
 * @param pypiExcludeNewer
 *            PyPI로 받을 때 이 날짜 뒤에 올라온 파일은 고르지 않는다({@code uv --exclude-newer}, 전이 의존성까지 그날의 것으로 묶는다)
 * @param binary
 *            이 PC에 맞는 공식 릴리스의 실행 파일(CI가 받는다). 없으면 받지 않는다
 */
public record PinnedTool(String name, String executable, List<String> versionArgs, String version,
        @Nullable String image, List<String> imageCommand, @Nullable String pypiPackage,
        @Nullable String pypiExcludeNewer, @Nullable ReleaseBinary binary) {

    public PinnedTool {
        versionArgs = List.copyOf(versionArgs);
        imageCommand = List.copyOf(imageCommand);
    }

    /** 이 버전 출력이 고정한 버전의 것인가(버전이 다른 숫자의 일부가 아니라 한 낱말로 있는가). */
    public boolean matchesVersion(String output) {
        int from = 0;
        while (true) {
            int at = output.indexOf(version, from);
            if (at < 0) {
                return false;
            }
            int end = at + version.length();
            boolean before = at == 0 || !isVersionChar(output.charAt(at - 1));
            boolean after = end == output.length() || !isVersionChar(output.charAt(end));
            if (before && after) {
                return true;
            }
            from = at + 1;
        }
    }

    private static boolean isVersionChar(char c) {
        return Character.isDigit(c) || c == '.';
    }
}
