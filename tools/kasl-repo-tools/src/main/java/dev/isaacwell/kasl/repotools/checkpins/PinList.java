package dev.isaacwell.kasl.repotools.checkpins;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.EnvFile;

/**
 * 고정 버전 점검의 대상 목록({@value #FILE}). 줄의 형식은 그 파일의 머리 주석에 있다. {@link #resolve}가 줄이 가리키는 파일에서 지금 고정한 값을 읽는다.
 */
public final class PinList {

    /** 대상 목록(저장소 루트에 대한 경로). */
    public static final String FILE = "scripts/pins.txt";

    /** 종류. */
    public enum Kind {
        IMAGE("image"), PYPI("pypi"), GITHUB_RELEASE("github-release"), NODE("node"), GRADLE("gradle");

        private final String word;

        Kind(String word) {
            this.word = word;
        }

        /** 목록에 적는 낱말. */
        public String word() {
            return word;
        }

        static Kind of(String word) {
            for (Kind kind : values()) {
                if (kind.word.equals(word)) {
                    return kind;
                }
            }
            throw new IllegalArgumentException("모르는 종류입니다: " + word);
        }
    }

    /**
     * 목록의 한 줄.
     *
     * @param name
     *            이름
     * @param file
     *            파일(저장소 루트에 대한 경로)
     * @param place
     *            자리({@code env:<키>}, {@code from}, {@code ref}, {@code file}, {@code wrapper}, {@code uses:<Action>})
     * @param kind
     *            종류
     * @param tags
     *            새 버전으로 볼 태그의 정규식. 없으면 지금 태그에서 만든다
     * @param tag
     *            자리에 태그가 없을 때의 태그
     * @param rebuilds
     *            같은 태그의 새 빌드를 보는가
     * @param scanBuilt
     *            취약점은 기반 이미지가 아니라 이 Containerfile로 만든 이미지에서 보는가
     */
    public record Row(String name, String file, String place, Kind kind, @Nullable String tags, @Nullable String tag,
            boolean rebuilds, boolean scanBuilt) {
    }

    /**
     * 줄과 그 줄이 가리키는 파일에서 읽은 지금 값.
     *
     * @param row
     *            목록의 줄
     * @param value
     *            파일에 적힌 값(이미지는 참조 전체, PyPI는 {@code 패키지==버전}, 릴리스는 주소나 태그)
     * @param version
     *            비교할 지금 버전(이미지는 태그)
     * @param source
     *            묻는 곳(이미지는 저장소, PyPI는 패키지, 릴리스는 {@code <소유자>/<저장소>}, Node·Gradle은 빈 문자열)
     * @param digest
     *            이미지의 다이제스트({@code sha256:…}). 이미지가 아니면 null
     * @param allowed
     *            새 버전으로 볼 태그
     */
    public record Pin(Row row, String value, String version, String source, @Nullable String digest,
            Pattern allowed) {

        /** 출처와 버전을 한 번만 조회하려고 묶는 키. 출처에 물을 내용이 같은 줄은 키가 같다. */
        public String key() {
            return row.kind()
                    .word() + " " + source + " " + version + " " + (digest == null ? "" : digest) + " "
                    + allowed
                            .pattern()
                    + " " + row.rebuilds();
        }
    }

    /** 이미지 참조: {@code <저장소>[:<태그>]@sha256:<다이제스트>}. 저장소의 첫 부분은 레지스트리 이름이고 점이 있어야 한다. */
    static final Pattern IMAGE_REFERENCE = Pattern
            .compile("([a-z0-9][a-z0-9.-]*\\.[a-z]+(?:/[a-z0-9._-]+)+)(?::([A-Za-z0-9._-]+))?@(sha256:[0-9a-f]{64})");

    private static final Pattern FROM = Pattern.compile("(?m)^FROM\\s+(\\S+)");

    private static final Pattern PYPI = Pattern.compile("([A-Za-z0-9._-]+)==(\\S+)");

    private static final Pattern GITHUB_DOWNLOAD = Pattern
            .compile("https://github\\.com/([^/]+/[^/]+)/releases/download/([^/]+)/[^@]+@sha256:[0-9a-f]{64}");

    private static final Pattern WRAPPER = Pattern
            .compile("(?m)^distributionUrl=.*/gradle-([^/]+)-(?:bin|all)\\.zip\\s*$");

    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private PinList() {
    }

    /** 목록을 읽는다. 형식이 틀리면 줄 번호를 적은 {@link IllegalArgumentException}. */
    public static List<Row> read(Path file) {
        try {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 목록 파일의 내용을 읽는다. */
    static List<Row> parse(String text) {
        List<Row> rows = new ArrayList<>();
        Set<String> names = new HashSet<>();
        String[] lines = text.split("\n", -1);
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\\s+", -1);
            if (fields.length < 4) {
                throw new IllegalArgumentException(FILE + " " + (index + 1) + "번째 줄: 이름, 파일, 자리, 종류가 있어야 합니다: " + line);
            }
            String tags = null;
            String tag = null;
            boolean rebuilds = true;
            boolean scanBuilt = false;
            for (int field = 4; field < fields.length; field++) {
                String option = fields[field];
                if (option.startsWith("tags=")) {
                    tags = option.substring("tags=".length());
                    Pattern.compile(tags);
                } else if (option.startsWith("tag=")) {
                    tag = option.substring("tag=".length());
                } else if (option.equals("rebuilds=no")) {
                    rebuilds = false;
                } else if (option.equals("scan=built") && fields[2].equals("from")) {
                    scanBuilt = true;
                } else {
                    throw new IllegalArgumentException(FILE + " " + (index + 1) + "번째 줄: 모르는 선택입니다: " + option);
                }
            }
            Kind kind;
            try {
                kind = Kind.of(fields[3]);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(FILE + " " + (index + 1) + "번째 줄: " + e.getMessage(), e);
            }
            if (!names.add(fields[0])) {
                throw new IllegalArgumentException(FILE + " " + (index + 1) + "번째 줄: 이름이 겹칩니다: " + fields[0]);
            }
            rows.add(new Row(fields[0], fields[1], fields[2], kind, tags, tag, rebuilds, scanBuilt));
        }
        return List.copyOf(rows);
    }

    /** 줄이 가리키는 파일에서 지금 값을 읽는다. 파일이나 자리가 없거나 값의 형식이 틀리면 {@link IllegalStateException}. */
    public static Pin resolve(Path root, Row row) {
        Path file = root.resolve(row.file());
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException(row.name() + ": 파일이 없습니다: " + row.file());
        }
        String value = locate(file, row);
        return switch (row.kind()) {
            case IMAGE -> image(row, value);
            case PYPI -> {
                Matcher matcher = PYPI.matcher(value);
                if (!matcher.matches()) {
                    throw new IllegalStateException(row.name() + ": <패키지>==<버전> 형식이 아닙니다: " + value);
                }
                yield pin(row, value, matcher.group(2), matcher.group(1), null);
            }
            case GITHUB_RELEASE -> {
                if (row.place()
                        .startsWith("uses:")) {
                    yield pin(row, value, value, row.place()
                            .substring("uses:".length()), null);
                }
                Matcher matcher = GITHUB_DOWNLOAD.matcher(value);
                if (!matcher.matches()) {
                    throw new IllegalStateException(
                            row.name() + ": GitHub 릴리스 주소(…/releases/download/<태그>/…@sha256:…)가 아닙니다: "
                                    + value);
                }
                yield pin(row, value, matcher.group(2), matcher.group(1), null);
            }
            case NODE, GRADLE -> pin(row, value, value.startsWith("v") ? value.substring(1) : value, "", null);
        };
    }

    private static Pin image(Row row, String value) {
        Matcher matcher = IMAGE_REFERENCE.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalStateException(row.name() + ": 이미지 참조(<저장소>:<태그>@sha256:<다이제스트>)가 아닙니다: " + value);
        }
        String tag = matcher.group(2) != null ? matcher.group(2) : row.tag();
        if (tag == null) {
            throw new IllegalStateException(row.name() + ": 이미지에 태그가 없습니다. 목록에 tag=를 주세요: " + value);
        }
        if (matcher.group(2) != null && row.tag() != null && !matcher.group(2)
                .equals(row.tag())) {
            throw new IllegalStateException(row.name() + ": 목록의 tag=" + row.tag() + "와 이미지의 태그가 다릅니다: " + value);
        }
        return pin(row, value, tag, matcher.group(1), matcher.group(3));
    }

    private static Pin pin(Row row, String value, String version, String source, @Nullable String digest) {
        String tags = row.tags() != null ? row.tags() : defaultPattern(version);
        Pattern allowed = Pattern.compile(tags);
        if (!allowed.matcher(version)
                .matches()) {
            throw new IllegalStateException(row.name() + ": 지금 버전 " + version + "가 tags=" + tags + "에 맞지 않습니다");
        }
        return new Pin(row, value, version, source, digest, allowed);
    }

    /** 지금 태그의 숫자 자리만 바꾼 정규식({@code v0.12.0} → {@code ^v\d+\.\d+\.\d+$}). */
    static String defaultPattern(String version) {
        StringBuilder pattern = new StringBuilder("^");
        Matcher digits = DIGITS.matcher(version);
        int last = 0;
        while (digits.find()) {
            if (digits.start() > last) {
                pattern.append(Pattern.quote(version.substring(last, digits.start())));
            }
            pattern.append("\\d+");
            last = digits.end();
        }
        if (last < version.length()) {
            pattern.append(Pattern.quote(version.substring(last)));
        }
        return pattern.append('$')
                .toString();
    }

    /** 파일에서 자리의 값을 찾는다. */
    static String locate(Path file, Row row) {
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String place = row.place();
        String found;
        if (place.startsWith("env:")) {
            found = EnvFile.parse(file, text)
                    .get(place.substring("env:".length()));
        } else if (place.equals("from")) {
            Matcher matcher = FROM.matcher(text);
            found = matcher.find() ? matcher.group(1) : null;
        } else if (place.equals("ref")) {
            Matcher matcher = IMAGE_REFERENCE.matcher(text);
            found = matcher.find() ? matcher.group() : null;
        } else if (place.equals("file")) {
            found = text.strip();
        } else if (place.equals("wrapper")) {
            Matcher matcher = WRAPPER.matcher(text);
            found = matcher.find() ? matcher.group(1) : null;
        } else if (place.startsWith("uses:")) {
            Matcher matcher = Pattern.compile("uses:\\s*" + Pattern.quote(place.substring("uses:".length()))
                    + "@[0-9a-f]{40}\\s+#\\s*(\\S+)")
                    .matcher(text);
            found = matcher.find() ? matcher.group(1) : null;
        } else {
            throw new IllegalStateException(row.name() + ": 모르는 자리입니다: " + place);
        }
        if (found == null || found.isBlank()) {
            throw new IllegalStateException(row.name() + ": " + row.file() + "에서 " + place + "를 찾지 못했습니다");
        }
        return found.strip();
    }

    /** {@link Pin#key}가 같은 줄끼리 묶는다. 순서는 묶음마다 첫 줄이 목록에 나온 순서다. */
    static Map<String, List<Pin>> group(List<Pin> pins) {
        Map<String, List<Pin>> groups = new LinkedHashMap<>();
        for (Pin pin : pins) {
            groups.computeIfAbsent(pin.key(), key -> new ArrayList<>())
                    .add(pin);
        }
        return groups;
    }
}
