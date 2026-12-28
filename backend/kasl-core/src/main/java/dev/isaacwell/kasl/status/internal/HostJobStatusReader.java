package dev.isaacwell.kasl.status.internal;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.status.HostJobState;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 서버 작업 결과 파일({@code kasl.status.dir}의 {@code <작업>.json})을 읽는다 ({@code docs/environment/README.md} "서버 작업 결과 파일").
 *
 * <p>
 * 서버 작업(백업, 악성프로그램 검사, 서명 업데이트, 접속기록 내보내기, 디스크 점검 등)은 앱 밖에서 돌고 결과를 파일로 남긴다. 앱은 이 폴더를 읽기 전용으로 연결해 읽기만 한다. 형식은 JSON 스키마
 * ({@value #SCHEMA_LOCATION})로 정의하고 그 파일로 검증한다. 서버 스크립트의 테스트도 같은 파일을 쓴다.
 *
 * <p>
 * 읽을 수 없거나 형식에 맞지 않는 파일은 예외를 던지지 않고 {@link HostJobState#UNREADABLE} 상태로 돌려준다. 결과 파일이 깨진 것 자체가 운영자에게 알릴 일이고, 파일 하나 때문에
 * 나머지 작업의 상태까지 못 보게 되면 안 된다. 지연은 {@link HostJobStatus#isOverdue(Instant)}로 판단한다.
 */
public final class HostJobStatusReader {

    /** 형식 정의(JSON 스키마)의 클래스패스 위치. 저장소에서는 {@code backend/kasl-core/src/main/resources/} 아래다. */
    public static final String SCHEMA_LOCATION = "kasl/schema/host-job-status.schema.json";

    /** 결과 파일의 크기 상한. 넘으면 읽지 않는다(탐지 목록이 길어도 이보다 작다). */
    static final long MAX_FILE_SIZE = 1024 * 1024;

    private static final String SUFFIX = ".json";

    private static final Pattern JOB_NAME = Pattern.compile("[a-z][a-z0-9-]{0,63}");

    private final @Nullable Path dir;

    private final Schema schema;

    /**
     * @param dir
     *            결과 파일 폴더. {@code null}이면(개발 환경에서 설정하지 않음) 읽을 것이 없다
     */
    public HostJobStatusReader(@Nullable Path dir) {
        this.dir = dir;
        this.schema = loadSchema();
    }

    /**
     * 작업 하나의 결과.
     *
     * @param job
     *            작업 이름(예: {@code backup})
     * @return 파일이 없으면 빈 값. 읽을 수 없으면 {@link HostJobState#UNREADABLE}
     * @throws IllegalArgumentException
     *             작업 이름의 모양이 틀렸을 때(폴더 밖의 파일을 가리키지 못하게 한다)
     */
    public Optional<HostJobStatus> read(String job) {
        if (!JOB_NAME.matcher(job)
                .matches()) {
            throw new IllegalArgumentException("작업 이름의 형식이 잘못됐습니다: " + job);
        }
        if (dir == null) {
            return Optional.empty();
        }
        Path file = dir.resolve(job + SUFFIX);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        return Optional.of(readFile(job, file));
    }

    /**
     * 폴더의 모든 결과(작업 이름 순). 임시 파일처럼 {@code .json}으로 끝나지 않는 파일은 건너뛴다.
     */
    public List<HostJobStatus> readAll() {
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        List<HostJobStatus> statuses = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*" + SUFFIX)) {
            for (Path file : files) {
                String name = file.getFileName()
                        .toString();
                String job = name.substring(0, name.length() - SUFFIX.length());
                if (JOB_NAME.matcher(job)
                        .matches()) {
                    statuses.add(readFile(job, file));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("결과 파일 폴더를 읽을 수 없습니다: " + dir, e);
        }
        statuses.sort(Comparator.comparing(HostJobStatus::job));
        return statuses;
    }

    private HostJobStatus readFile(String job, Path file) {
        String json;
        try {
            if (Files.size(file) > MAX_FILE_SIZE) {
                return HostJobStatus.unreadable(job, "파일이 너무 큽니다");
            }
            json = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return HostJobStatus.unreadable(job, "파일을 읽을 수 없습니다: " + e.getClass()
                    .getSimpleName());
        }
        List<Error> errors;
        try {
            errors = schema.validate(json, InputFormat.JSON,
                    context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)));
        } catch (RuntimeException e) {
            return HostJobStatus.unreadable(job, "JSON이 아닙니다");
        }
        if (!errors.isEmpty()) {
            // 값은 넣지 않고 어느 항목이 어떤 규칙에 걸렸는지만 남긴다.
            Error first = errors.getFirst();
            return HostJobStatus.unreadable(job, "형식 정의에 맞지 않습니다: " + first.getInstanceLocation() + " ("
                    + first.getKeyword() + ")");
        }
        try {
            return toStatus(job, Json.readObject(json));
        } catch (IllegalArgumentException | DateTimeParseException e) {
            return HostJobStatus.unreadable(job, "값을 읽을 수 없습니다");
        }
    }

    private static HostJobStatus toStatus(String job, Map<String, Object> root) {
        if (!job.equals(root.get("job"))) {
            return HostJobStatus.unreadable(job, "파일 이름과 job 값이 다릅니다");
        }
        HostJobState state = HostJobState.valueOf(String.valueOf(root.get("result"))
                .toUpperCase(Locale.ROOT));
        Map<String, Object> details = Map.of();
        if (root.get("details") instanceof Map<?, ?> map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> typed = (Map<String, Object>) map;
            details = typed;
        }
        return new HostJobStatus(job, state, instant(root.get("started_at")), instant(root.get("finished_at")),
                root.get("message") instanceof String message ? message : null, instant(root.get("next_expected_by")),
                details);
    }

    private static @Nullable Instant instant(@Nullable Object value) {
        if (value instanceof String text) {
            return OffsetDateTime.parse(text)
                    .toInstant();
        }
        return null;
    }

    private static Schema loadSchema() {
        try (InputStream input = HostJobStatusReader.class.getClassLoader()
                .getResourceAsStream(SCHEMA_LOCATION)) {
            if (input == null) {
                throw new IllegalStateException("클래스패스에 형식 정의가 없습니다: " + SCHEMA_LOCATION);
            }
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                    .getSchema(input);
        } catch (IOException e) {
            throw new UncheckedIOException("형식 정의를 읽을 수 없습니다: " + SCHEMA_LOCATION, e);
        }
    }
}
