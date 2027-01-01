package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 서버 명령으로 일회용 링크(첫 관리자 설정, 점검 중 확인)를 발급받는다. 개발용 실행과 실제 서버 E2E가 함께 쓴다.
 *
 * <p>
 * 링크는 비밀번호와 같아 명령의 표준 출력으로만 받고 화면과 기록에 남기지 않는다. 그런데 앱은 오류도 표준 출력에 쓰므로 표준 오류만 기록하면 발급이 실패한 까닭이 사라진다. 그래서 실패했을 때는 표준 출력에서
 * 링크와 토큰을 가리고 기록에 덧붙인다.
 */
public final class LinkIssue {

    /** 가린 자리에 남기는 글. */
    static final String MASK = "(가림)";

    /** 주소의 {@code #} 뒤(토큰의 자리). */
    private static final Pattern FRAGMENT = Pattern.compile("(://[^\\s#]*#)([^\\s\"'<>]+)");

    /** 링크를 벗어나 따로 적힌 토큰의 모양: 32바이트의 base64url은 43글자, 16진수는 64글자다. 클래스·설정 이름은 점으로 나뉘어 이만큼 길지 않다. */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{40,}");

    private LinkIssue() {
    }

    /** 첫 관리자 설정 링크({@code <주소>/…#<토큰>})의 모양. */
    public static Pattern setupLink(String baseUrl) {
        return Pattern.compile("^" + Pattern.quote(baseUrl) + "/\\S*#\\S*");
    }

    /**
     * 명령을 돌리고 링크를 모은다. 실패했거나 링크가 없으면 가린 출력을 기록에 남긴다.
     *
     * @param command
     *            발급하는 서버 명령
     * @param link
     *            줄 첫머리의 링크 모양
     * @param log
     *            기록 파일. 표준 오류와, 실패했을 때의 표준 출력(링크를 가린 것)을 쓴다
     * @return 링크. 발급하지 못했으면 빈 목록
     */
    public static List<String> run(Proc command, Pattern link, Path log) {
        ProcResult result = command.capture()
                .stderr(Sink.file(log))
                .run();
        List<String> links = result.ok() ? links(result.stdout(), link) : List.of();
        if (links.isEmpty()) {
            try {
                Files.writeString(log, masked(result.stdout()), StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return links;
    }

    /** 줄마다 맨 앞에서 형식에 맞는 부분만 모은다. */
    public static List<String> links(String output, Pattern link) {
        List<String> found = new ArrayList<>();
        for (String line : output.split("\\R", -1)) {
            Matcher matcher = link.matcher(line);
            if (matcher.find()) {
                found.add(matcher.group());
            }
        }
        return found;
    }

    /** 링크의 토큰과, 그 토큰이나 토큰 모양의 글자가 나온 곳을 모두 가린다. 주소는 남긴다. */
    static String masked(String output) {
        String text = output;
        Matcher matcher = FRAGMENT.matcher(output);
        while (matcher.find()) {
            // #token=… 모양이면 값만 따로 적힌 곳도 가리게 이름을 뗀다
            String token = matcher.group(2)
                    .substring(matcher.group(2)
                            .indexOf('=') + 1);
            // 짧은 것(#top 등)을 온 글에서 바꾸면 다른 글까지 깨진다. 링크 안의 것은 아래에서 길이와 관계없이 가린다
            if (token.length() >= LogLeaks.MIN_LENGTH) {
                text = text.replace(token, MASK);
            }
        }
        text = FRAGMENT.matcher(text)
                .replaceAll("$1" + Matcher.quoteReplacement(MASK));
        return TOKEN.matcher(text)
                .replaceAll(Matcher.quoteReplacement(MASK));
    }
}
