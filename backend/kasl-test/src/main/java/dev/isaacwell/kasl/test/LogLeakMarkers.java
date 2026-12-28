package dev.isaacwell.kasl.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * 로그 전체 누출 검사의 표시 값.
 *
 * <p>
 * 테스트가 쓰는 비밀스러운 값(링크의 토큰, 복구 코드, 세션 id, 가짜 전화번호 등)을 여기에 알려 두면, 테스트 작업이 끝난 뒤 Gradle 플러그인이 그 작업의 <b>출력 전체</b>(테스트 JVM의 표준
 * 출력과 표준 오류: 앱의 로그가 모두 여기로 나온다)에서 이 값들을 찾는다. 한 건이라도 나오면 빌드가 실패한다. 링크 토큰, 복구 코드, 세션 쿠키는 {@link AdminTestClient}와
 * {@link AdminBrowser}가 알아서 알린다. 기능의 테스트는 개인정보를 흉내 낸 값을 넣을 때 직접 알린다.
 *
 * <pre>
 * LogLeakMarkers.register("010-5550-0199");
 * </pre>
 *
 * <p>
 * 값은 Gradle이 시스템 속성 {@value #FILE_PROPERTY}로 준 파일에 한 줄씩 쌓인다. 이 속성이 없으면(IDE에서 테스트 하나를 돌릴 때) 파일에 쓰지 않는다. 검사는 값을 출력의 <b>부분
 * 문자열</b>로 찾는다(한글·빈칸이 든 값, 다른 글자에 붙어 찍힌 값, 긴 값의 앞부분만 찍힌 것도 잡힌다). {@value #MIN_LENGTH}자보다 짧은 값과 줄바꿈이 든 값은 찾을 수 없으므로
 * <b>조용히 빼지 않고 예외로 거부한다</b>: 테스트의 값을 길고 흔하지 않은 것으로 바꾼다.
 */
public final class LogLeakMarkers {

    /** 표시 값을 쌓을 파일의 경로를 주는 시스템 속성. */
    public static final String FILE_PROPERTY = "kasl.log-leak.markers";

    /** 받는 값의 최소 길이. */
    public static final int MIN_LENGTH = 8;

    /** 파일에서 "찾을 값" 줄을 알리는 머리 글자. 줄의 첫 글자는 언제나 종류이고 값은 그 뒤다: 값의 첫 글자가 종류로 읽히지 않는다. */
    public static final String MARKER_PREFIX = "+";

    /** 파일에서 "일부러 내보낸 값" 줄을 알리는 머리 글자. */
    public static final String ALLOWED_PREFIX = "!";

    private static final Set<String> REGISTERED = ConcurrentHashMap.newKeySet();

    private static final Set<String> ALLOWED = ConcurrentHashMap.newKeySet();

    private LogLeakMarkers() {
    }

    /**
     * 로그에 나오면 안 되는 값을 알린다. null은 건너뛴다(없는 쿠키 등).
     *
     * @throws IllegalArgumentException
     *             값이 {@value #MIN_LENGTH}자보다 짧거나 줄바꿈이 들어 있으면(검사가 찾을 수 없는 값이다)
     */
    public static void register(@Nullable String... values) {
        if (values == null) {
            return;
        }
        String file = System.getProperty(FILE_PROPERTY);
        for (String value : values) {
            if (value == null) {
                continue;
            }
            if (value.length() < MIN_LENGTH || value.contains("\n") || value.contains("\r")) {
                // 값 자체는 찍지 않는다(이 메시지도 테스트 출력이다)
                throw new IllegalArgumentException("로그 누출 검사가 찾을 수 없는 표시 값입니다(길이 " + value.length() + "): " + MIN_LENGTH
                        + "자 이상이고 줄바꿈이 없어야 합니다. 테스트의 값을 길고 흔하지 않은 것으로 바꾸세요");
            }
            if (file == null || file.isBlank() || ALLOWED.contains(value) || !REGISTERED.add(value)) {
                continue;
            }
            append(Path.of(file), MARKER_PREFIX + value);
        }
    }

    /**
     * 표준 출력에 <b>일부러</b> 내보내는 값을 검사에서 뺀다. 서버 명령이 운영자에게 보이려고 찍는 값(재설정 링크의 토큰)처럼 출력이 곧 기능인 경우에만 쓴다. 로그에 찍힌 값을 덮으려고 쓰지 않는다.
     * 앞서 알린 값이어도 빠진다.
     */
    public static void allowPrinted(String value) {
        String file = System.getProperty(FILE_PROPERTY);
        if (file == null || file.isBlank() || value.contains("\n") || value.contains("\r") || !ALLOWED.add(value)) {
            return;
        }
        append(Path.of(file), ALLOWED_PREFIX + value);
    }

    private static synchronized void append(Path file, String value) {
        try {
            Path parent = file.toAbsolutePath()
                    .getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, value + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("로그 누출 검사의 표시 값을 쓰지 못했습니다: " + file, e);
        }
    }
}
