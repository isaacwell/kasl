package dev.isaacwell.kasl.repotools.checktemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 새 사이트 생성기({@code java -jar kasl-new-site-<버전>.jar})에 줄 인자를 명령줄과 UTF-8 답변 파일({@code --answers})로 나눈다.
 *
 * <p>
 * Windows에서는 {@code --set} 값이 명령줄을 거치며 바뀔 수 있다.
 * <ul>
 * <li>큰따옴표: {@code ProcessBuilder}는 기본({@code jdk.lang.Process.allowAmbiguousCommands=true})으로 빈칸이 든 인자를 큰따옴표로 감싸기만 하고
 * 안의 큰따옴표를 이스케이프하지 않는다(JDK {@code java/lang/ProcessImpl.java}(windows)의 {@code createCommandLine}:
 * {@code VERIFICATION_LEGACY}는 인자를 그대로 붙인다). 그래서 {@code java} 실행기가 인자를 다르게 나눈다.</li>
 * <li>ASCII 밖의 글자: {@code java} 실행기는 명령줄을 ANSI 코드 페이지로 받아 그 코드 페이지에 없는 글자를 {@code ?}로 바꾼다(한국어 Windows의 MS949에는 한글이 있지만
 * 다른 언어의 Windows에는 없다).</li>
 * </ul>
 * 검사가 보려는 것은 생성기가 값을 채운 결과이므로, 그런 값은 OS와 상관없이 답변 파일로 옮긴다. 답변 파일은 한 줄에 하나라 줄바꿈이 든 값은 {@code --set}에 둔다.
 */
final class GeneratorArgs {

    private GeneratorArgs() {
    }

    /**
     * @param onCommandLine
     *            명령줄에 남길 인자
     * @param answerLines
     *            답변 파일의 줄({@code 이름=값}). 비면 답변 파일을 쓰지 않는다
     */
    record Split(List<String> onCommandLine, List<String> answerLines) {
    }

    /** {@code args}의 {@code --set 이름=값} 중 명령줄에서 바뀔 수 있는 값을 답변 파일 줄로 옮긴다. 나머지 인자는 순서대로 둔다. */
    static Split split(List<String> args) {
        List<String> onCommandLine = new ArrayList<>();
        List<String> answerLines = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("--set") && i + 1 < args.size() && movable(args.get(i + 1))) {
                answerLines.add(args.get(++i));
            } else {
                onCommandLine.add(arg);
            }
        }
        return new Split(onCommandLine, answerLines);
    }

    /** 명령줄에서 바뀔 수 있고(큰따옴표, ASCII 밖의 글자) 답변 파일 한 줄에 담기는(줄바꿈 없음) 값인가. */
    static boolean movable(String pair) {
        if (pair.indexOf('\n') >= 0 || pair.indexOf('\r') >= 0) {
            return false;
        }
        return pair.chars()
                .anyMatch(c -> c == '"' || c > 0x7E);
    }
}
