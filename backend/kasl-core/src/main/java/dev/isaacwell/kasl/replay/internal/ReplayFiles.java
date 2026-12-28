package dev.isaacwell.kasl.replay.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 다시 적용 기록 파일의 이름 규칙, 읽기, 정리.
 */
public final class ReplayFiles {

    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private static final Pattern FILE_NAME = Pattern.compile("replay-(\\d{8})-([A-Za-z0-9_-]+)\\.jsonl");

    /**
     * 감사 버킷에 올린 조각의 이름: {@code <시각 HHMMSS>-<순번>-<기록 파일 이름>}. 올리는 서버 작업(권장 인프라는 감사 반출 작업)이 만든다.
     */
    private static final Pattern UPLOADED_NAME = Pattern
            .compile("\\d{6}-\\d{6,}-replay-(\\d{8})-[A-Za-z0-9_-]+\\.jsonl");

    /** 감사 버킷의 날짜 폴더: {@code replay/<YYYY-MM-DD>/}. */
    private static final Pattern UPLOAD_FOLDER = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private static final Comparator<ReplayRecord> ORDER = Comparator.comparing(ReplayRecord::at)
            .thenComparing(ReplayRecord::writer)
            .thenComparingLong(ReplayRecord::seq);

    private ReplayFiles() {
    }

    /**
     * 파일 이름: {@code replay-<날짜(UTC)>-<인스턴스 표시>.jsonl}.
     */
    public static String fileName(LocalDate date, String writerId) {
        return "replay-" + DATE.format(date) + "-" + writerId + ".jsonl";
    }

    /**
     * 인스턴스 이름을 파일 이름에 쓸 수 있는 글자로 바꾼다.
     */
    public static String sanitize(String instanceId) {
        String cleaned = instanceId.replaceAll("[^A-Za-z0-9_-]", "_");
        return cleaned.isEmpty() ? "app" : cleaned;
    }

    /**
     * 폴더의 기록 가운데 {@code since}부터(포함) 쓴 것을 시각, 인스턴스, 순번 순서로 읽는다.
     *
     * <p>
     * 읽는 것은 두 가지다: 앱이 쓴 파일({@code replay-<날짜>-<인스턴스 표시>.jsonl})과, 감사 버킷에서 <b>올린 모양 그대로</b> 내려받은 조각
     * ({@code <날짜>/<시각>-<순번>-replay-….jsonl}, 날짜 폴더 없이 한 폴더에 모아도 된다). 같은 기록({@code <인스턴스 표시>#<순번>})이 양쪽에 있으면 한 번만 읽는다.
     *
     * <p>
     * 이 규칙에 맞지 않는 것(다른 이름의 파일, 다른 이름의 하위 폴더, 날짜 폴더 안의 다른 것, 열 수 없는 파일, 파일 가운데의 깨진 줄)은 건너뛰되 {@link Batch#unreadable()}에
     * 담아 알린다. 조용히 0건이 되지 않게 하기 위해서다. 파일은 바이트로 읽어 줄마다 따로 디코딩하므로 깨진 줄 하나가 나머지를 막지 않는다. 앱이 쓰다가 죽어 줄 끝 없이 끊긴 마지막 줄은 커밋되지 않은
     * 트랜잭션의 것이라 {@link Batch#tornLines()}로 따로 알린다.
     */
    public static Batch read(Path dir, Instant since) {
        Listing listing = listing(dir);
        List<String> unreadable = new ArrayList<>(listing.unrecognized());
        List<String> torn = new ArrayList<>();
        Map<String, ReplayRecord> records = new LinkedHashMap<>();
        LocalDate sinceDate = since.atZone(ZoneOffset.UTC)
                .toLocalDate();
        int filesInRange = 0;
        for (Source source : listing.sources()) {
            byte[] bytes;
            try {
                bytes = Files.readAllBytes(source.path());
            } catch (IOException e) {
                unreadable.add(source.label());
                continue;
            }
            if (!source.date()
                    .isBefore(sinceDate)) {
                filesInRange++;
            }
            readLines(source, bytes, since, records, unreadable, torn);
        }
        List<ReplayRecord> sorted = new ArrayList<>(records.values());
        sorted.sort(ORDER);
        return new Batch(sorted, unreadable, torn, filesInRange);
    }

    private static void readLines(Source source, byte[] bytes, Instant since, Map<String, ReplayRecord> records,
            List<String> unreadable, List<String> torn) {
        int lineNumber = 0;
        int start = 0;
        while (start < bytes.length) {
            int end = start;
            while (end < bytes.length && bytes[end] != '\n') {
                end++;
            }
            lineNumber++;
            boolean terminated = end < bytes.length;
            String line = decode(bytes, start, end - start);
            start = end + 1;
            if (line != null && line.isBlank()) {
                continue;
            }
            ReplayRecord record = line == null ? null : parse(line);
            if (record == null) {
                String label = source.label() + ":" + lineNumber;
                if (!terminated && !source.uploaded()) {
                    torn.add(label);
                } else {
                    unreadable.add(label);
                }
            } else if (!record.at()
                    .isBefore(since)) {
                records.putIfAbsent(record.id(), record);
            }
        }
    }

    /** 한 줄을 엄격하게 디코딩한다. UTF-8이 아니면(잘린 다바이트 문자 등) {@code null}. */
    private static @Nullable String decode(byte[] bytes, int offset, int length) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, length))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /**
     * 읽은 결과.
     *
     * @param records
     *            적용할 기록(시각, 인스턴스, 순번 순서)
     * @param unreadable
     *            읽지 못한 것: 규칙에 맞지 않는 파일·폴더의 이름, 열 수 없는 파일, 깨진 줄({@code 파일:줄 번호}). 운영자가 확인해야 한다
     * @param tornLines
     *            앱이 쓰다가 끊긴 마지막 줄({@code 파일:줄 번호}). 커밋되지 않은 트랜잭션의 것이라 적용할 것이 없다
     * @param filesInRange
     *            이름의 날짜가 {@code since}의 날짜(UTC)와 같거나 뒤인 기록 파일 수. 0이면 그 기간의 기록 파일이 폴더에 없다
     */
    public record Batch(List<ReplayRecord> records, List<String> unreadable, List<String> tornLines, int filesInRange) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public Batch {
            records = List.copyOf(records);
            unreadable = List.copyOf(unreadable);
            tornLines = List.copyOf(tornLines);
        }
    }

    private record Source(Path path, String label, LocalDate date, boolean uploaded) {
    }

    private record Listing(List<Source> sources, List<String> unrecognized) {
    }

    /**
     * 날짜가 {@code before}보다 앞선 파일을 지운다.
     *
     * @return 지운 파일 수
     */
    public static int deleteOlderThan(Path dir, LocalDate before) {
        int deleted = 0;
        for (Path file : list(dir)) {
            LocalDate date = dateOf(file);
            if (date != null && date.isBefore(before)) {
                try {
                    Files.deleteIfExists(file);
                    deleted++;
                } catch (IOException e) {
                    throw new UncheckedIOException("다시 적용 기록 파일을 지울 수 없습니다: " + file.getFileName(), e);
                }
            }
        }
        for (Path folder : entries(dir)) {
            String name = folder.getFileName()
                    .toString();
            if (!UPLOAD_FOLDER.matcher(name)
                    .matches() || !Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(name);
            } catch (DateTimeParseException e) {
                continue;
            }
            if (date.isBefore(before)) {
                deleted += deleteDownloaded(folder);
            }
        }
        return deleted;
    }

    /** 복원 때 내려받아 둔 날짜 폴더의 조각을 지우고, 비었으면 폴더도 지운다. 다른 것이 들어 있으면 그것과 폴더는 둔다. */
    private static int deleteDownloaded(Path folder) {
        int deleted = 0;
        boolean empty = true;
        try {
            for (Path file : entries(folder)) {
                if (source(file, "", true) != null) {
                    Files.deleteIfExists(file);
                    deleted++;
                } else {
                    empty = false;
                }
            }
            if (empty) {
                Files.deleteIfExists(folder);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("내려받은 다시 적용 기록을 지울 수 없습니다: " + folder.getFileName(), e);
        }
        return deleted;
    }

    /** 앱이 쓴 파일만(정리 대상). */
    private static List<Path> list(Path dir) {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "replay-*.jsonl")) {
            for (Path file : stream) {
                if (dateOf(file) != null) {
                    files.add(file);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("다시 적용 기록 폴더를 읽을 수 없습니다", e);
        }
        files.sort(Comparator.comparing(file -> file.getFileName()
                .toString()));
        return files;
    }

    private static Listing listing(Path dir) {
        List<Source> sources = new ArrayList<>();
        List<String> unrecognized = new ArrayList<>();
        for (Path entry : entries(dir)) {
            String name = entry.getFileName()
                    .toString();
            if (name.startsWith(".")) {
                continue;
            }
            if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                if (UPLOAD_FOLDER.matcher(name)
                        .matches()) {
                    for (Path inner : entries(entry)) {
                        String innerName = inner.getFileName()
                                .toString();
                        Source source = source(inner, name + "/" + innerName, true);
                        if (source == null || !source.uploaded()) {
                            unrecognized.add(name + "/" + innerName);
                        } else {
                            sources.add(source);
                        }
                    }
                } else {
                    unrecognized.add(name + "/");
                }
                continue;
            }
            Source source = source(entry, name, false);
            if (source == null) {
                unrecognized.add(name);
            } else {
                sources.add(source);
            }
        }
        sources.sort(Comparator.comparing(Source::label));
        unrecognized.sort(Comparator.naturalOrder());
        return new Listing(sources, unrecognized);
    }

    private static List<Path> entries(Path dir) {
        List<Path> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                entries.add(entry);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("다시 적용 기록 폴더를 읽을 수 없습니다", e);
        }
        return entries;
    }

    /** 이름이 규칙에 맞는 보통 파일이면 읽을 것으로 돌려준다. 심볼릭 링크는 따라가지 않는다. */
    private static @Nullable Source source(Path file, String label, boolean inUploadFolder) {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        String name = file.getFileName()
                .toString();
        Matcher uploaded = UPLOADED_NAME.matcher(name);
        if (uploaded.matches()) {
            LocalDate date = parseDate(uploaded.group(1));
            return date == null ? null : new Source(file, label, date, true);
        }
        if (inUploadFolder) {
            return null;
        }
        LocalDate date = dateOf(file);
        return date == null ? null : new Source(file, label, date, false);
    }

    private static @Nullable LocalDate dateOf(Path file) {
        Matcher matcher = FILE_NAME.matcher(file.getFileName()
                .toString());
        if (!matcher.matches()) {
            return null;
        }
        return parseDate(matcher.group(1));
    }

    private static @Nullable LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text, DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static @Nullable ReplayRecord parse(String line) {
        try {
            Map<String, Object> json = Json.readObject(line);
            if (!(json.get("target") instanceof Map<?, ?> target) || !(json.get("seq") instanceof Number seq)) {
                return null;
            }
            Object payload = json.get("payload");
            Map<String, @Nullable Object> payloadMap = new LinkedHashMap<>();
            if (payload instanceof Map<?, ?> map) {
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    payloadMap.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return new ReplayRecord(Instant.parse(text(json.get("at"))), text(json.get("writer")), seq.longValue(),
                    text(json.get("kind")), new ReplayTarget(text(target.get("type")), text(target.get("id"))),
                    text(json.get("tx")), payloadMap);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            return null;
        }
    }

    private static String text(@Nullable Object value) {
        if (value instanceof String text) {
            return text;
        }
        throw new IllegalArgumentException("문자열 값이 아닙니다");
    }
}
