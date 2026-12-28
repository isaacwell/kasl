package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.retention.RetentionHold;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 방문자 접속 로그 보전 요청을 서버 작업에 넘기는 파일 ({@code docs/manual/operator/05-server-commands.md} "접속 로그 보전"). 앱은 로그를 읽지도 내려받지도 않는다:
 * 살아 있는 접속 로그 보전(기간, IP, 만료일)과 해제·만료된 보전의 번호만 이 파일에 적고, 서버 작업({@code kasl-log-preserve sync}, 매시)이 살아 있는 보전의 로그를 접속 로그
 * 파기와 따로 두며 끝난 보전의 사본을 지운다. 어느 쪽에도 없는 번호의 사본은 지우지 않는다: DB를 복원하면 백업 뒤에 등록하거나 연장한 보전이 사라지거나 만료로 돌아오는데, 이것을 끝난 것으로 보면 되살릴
 * 수 없는 로그를 지우게 된다.
 *
 * <p>
 * 형식(한 줄 JSON, 임시 파일에 쓴 뒤 이름을 바꿔 통째로 바꾼다):
 * {@code {"version":1,"generatedAt":"…Z","preservations":[{"id":12,"from":"…Z","to":"…Z","ip":"203.0.113.5","expiresOn":"2027-03-05"}],"ended":[9]}}.
 * {@code from}은 포함, {@code to}는 제외이고, {@code ip}가 {@code null}이면 그 기간의 모든 줄이다. {@code ended}는 해제했거나 만료된 보전의 번호다.
 */
public final class AccessLogRequestWriter {

    /** 파일 형식의 버전. 서버 작업이 같은 버전만 읽는다. */
    public static final int VERSION = 1;

    private final Path file;

    private final Clock clock;

    /**
     * @param file
     *            요청 파일(운영: {@code /data/log-preserve/access-log.json}, 서버의 {@code /srv/<사이트>/log-preserve/requests/})
     * @param clock
     *            현재 시각의 출처
     */
    public AccessLogRequestWriter(Path file, Clock clock) {
        this.file = file;
        this.clock = clock;
    }

    /**
     * 요청 파일의 위치.
     */
    public Path file() {
        return file;
    }

    /**
     * 접속 로그 보전으로 요청 파일을 통째로 바꾼다.
     *
     * @param active
     *            살아 있는 보전
     * @param ended
     *            해제했거나 만료된 보전의 번호
     * @throws UncheckedIOException
     *             파일을 쓰지 못할 때
     */
    public synchronized void write(List<RetentionHold> active, List<Long> ended) {
        List<Map<String, Object>> preservations = new ArrayList<>();
        for (RetentionHold hold : active) {
            RetentionHold.LogScope scope = hold.logScope();
            if (scope == null) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", hold.id());
            entry.put("from", scope.from()
                    .toString());
            entry.put("to", scope.to()
                    .toString());
            entry.put("ip", scope.ip());
            entry.put("expiresOn", hold.expiresOn()
                    .toString());
            preservations.add(entry);
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("version", VERSION);
        content.put("generatedAt", clock.instant()
                .toString());
        content.put("preservations", preservations);
        content.put("ended", ended);
        try {
            Path dir = file.toAbsolutePath()
                    .getParent();
            Files.createDirectories(dir);
            Path temp = Files.createTempFile(dir, file.getFileName()
                    .toString(), ".tmp");
            try {
                try (FileOutputStream output = new FileOutputStream(temp.toFile())) {
                    output.write((Json.write(content) + "\n").getBytes(StandardCharsets.UTF_8));
                    output.getFD()
                            .sync();
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("접속 로그 보전 요청 파일을 쓰지 못했습니다: " + file, e);
        }
    }
}
