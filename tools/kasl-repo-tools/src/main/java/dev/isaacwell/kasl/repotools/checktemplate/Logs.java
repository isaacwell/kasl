package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.ChildOutput;

/**
 * 기록 파일에서 줄을 읽고 찾는다. 기록은 하위 프로세스의 출력이라 줄마다 UTF-8, 아니면 Windows의 기본 문자셋으로 읽는다({@link ChildOutput}: 만든 사이트의
 * {@code kasl.cmd}가 띄운 Java는 출력이 파이프면 한국어 Windows에서 MS949로 쓴다). 리눅스·macOS에서 깨진 UTF-8은 대체 문자로 읽는다(빌드 기록에 섞일 수 있다).
 */
final class Logs {

    private Logs() {
    }

    /** 글자 색·굵기 코드(SGR, {@code ESC[…m}). */
    private static final Pattern ANSI_COLOR = Pattern.compile("\u001B\\[[0-9;]*m");

    /** 파일의 줄들. 없으면 빈 목록. 줄 끝의 {@code \r}과 글자 색 코드는 뗀다. */
    static List<String> lines(Path file) {
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            return lines(Files.readAllBytes(file), null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * @param fallback
     *            UTF-8로 맞지 않는 줄을 읽을 문자셋. null이면 이 OS의 것({@link ChildOutput#decode(byte[])}). 테스트가 Windows의 MS949를 흉내 낼
     *            때 준다
     */
    static List<String> lines(byte[] bytes, @Nullable Charset fallback) {
        String text = fallback == null ? ChildOutput.decode(bytes) : ChildOutput.decode(bytes, fallback);
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            String plain = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            // Windows에서는 파이프여도 색을 넣는 도구(vitest 등)가 있어 글자 색 코드를 떼고 본다
            lines.add(ANSI_COLOR.matcher(plain)
                    .replaceAll(""));
        }
        if (!lines.isEmpty() && lines.getLast()
                .isEmpty()) {
            lines.removeLast();
        }
        return lines;
    }

    /** 마지막 {@code count}줄. */
    static List<String> tail(Path file, int count) {
        List<String> lines = lines(file);
        return lines.subList(Math.max(0, lines.size() - count), lines.size());
    }

    /** 정규식에 맞는 부분이 있는 줄들. */
    static List<String> grep(Path file, String regex) {
        Pattern pattern = Pattern.compile(regex);
        return lines(file).stream()
                .filter(line -> pattern.matcher(line)
                        .find())
                .toList();
    }

    /** 정규식에 맞는 부분이 있는 줄이 있는가. */
    static boolean contains(Path file, String regex) {
        return !grep(file, regex).isEmpty();
    }

    /** 이 글이 그대로 들어 있는 줄이 있는가(정규식이 아니다). */
    static boolean containsText(Path file, String text) {
        return lines(file).stream()
                .anyMatch(line -> line.contains(text));
    }

    /** 이 문구가 있는가. 긴 안내는 80칸에서 줄이 나뉘므로 줄바꿈과 들여쓰기를 공백 하나로 본다. */
    static boolean containsFoldedText(Path file, String text) {
        return String.join(" ", lines(file)).replaceAll("\\s+", " ").contains(text);
    }

    /** 이 글과 전체가 같은 줄이 있는가. */
    static boolean hasLine(Path file, String line) {
        return lines(file).contains(line);
    }

    /**
     * 정규식에 맞는 줄과 그 뒤 {@code after}줄을 앞에서부터 {@code max}줄까지. {@code grep -n -A}처럼 맞는 줄은 {@code 번호:줄}, 뒤의 줄은 {@code 번호-줄}로
     * 적고, 이어지지 않는 곳에는 {@code --}를 넣는다.
     */
    static List<String> grepContext(Path file, String regex, int after, int max) {
        Pattern pattern = Pattern.compile(regex);
        List<String> lines = lines(file);
        List<String> out = new ArrayList<>();
        int printedUntil = -1;
        int contextUntil = -1;
        for (int i = 0; i < lines.size(); i++) {
            boolean match = pattern.matcher(lines.get(i))
                    .find();
            if (match || i <= contextUntil) {
                if (printedUntil >= 0 && i > printedUntil + 1) {
                    out.add("--");
                }
                out.add((i + 1) + (match ? ":" : "-") + lines.get(i));
                printedUntil = i;
                if (match) {
                    contextUntil = i + after;
                }
            }
        }
        return out.subList(0, Math.min(max, out.size()));
    }
}
