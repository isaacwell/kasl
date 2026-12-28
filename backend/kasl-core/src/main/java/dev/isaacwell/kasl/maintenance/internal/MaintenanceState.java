package dev.isaacwell.kasl.maintenance.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 점검 모드인지와 지금의 점검 회차를 점검 표시 파일({@code maint on}이 만드는 {@code maint/on})에서 읽는다.
 *
 * <p>
 * Caddy가 같은 파일을 요청마다 보고 점검 안내를 낸다. 앱은 확인 링크로 받은 쿠키가 "지금 회차의 것"인지 가르는 데 이 파일을 쓴다. 회차는 파일의 내용이다({@code maint on}이 켠 시각과
 * 무작위 값을 적는다): 끄고 다시 켜면 회차가 바뀌어 앞 회차의 링크와 쿠키가 무효가 된다. 파일을 읽을 수 없으면 점검 중이 아닌 것으로 보지 않고 "회차를 모르는 점검 중"으로 본다(닫힌 쪽): 그때는 어떤
 * 쿠키도 통과하지 않는다.
 *
 * <p>
 * 요청마다 작은 파일 하나를 읽는다. 경로를 설정하지 않았으면({@code kasl.maintenance.marker}, 개발 환경) 늘 점검 중이 아니다.
 */
public final class MaintenanceState {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceState.class);

    /** 회차의 최대 길이. 표시 파일의 내용이 이보다 길면 앞부분만 쓴다. */
    static final int MAX_ROUND_LENGTH = 200;

    /** 회차를 알 수 없을 때의 값. 이 회차의 서명 키는 만들지 않는다. */
    static final String UNREADABLE_ROUND = "";

    private final @Nullable Path marker;

    /**
     * @param marker
     *            점검 표시 파일. 없으면 {@code null}(늘 점검 중이 아니다)
     */
    public MaintenanceState(@Nullable Path marker) {
        this.marker = marker;
    }

    /**
     * 표시 파일의 경로를 설정했는지.
     */
    public boolean configured() {
        return marker != null;
    }

    /**
     * 지금의 점검 회차. 점검 중이 아니면 빈 값이다. 표시 파일은 있는데 읽을 수 없으면 빈 글자({@value #UNREADABLE_ROUND})다.
     */
    public Optional<String> currentRound() {
        if (marker == null) {
            return Optional.empty();
        }
        try {
            String content = Files.readString(marker, StandardCharsets.UTF_8)
                    .strip();
            if (content.length() > MAX_ROUND_LENGTH) {
                content = content.substring(0, MAX_ROUND_LENGTH);
            }
            return Optional.of(content.isEmpty() ? "empty" : content);
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            if (Files.exists(marker)) {
                log.warn("점검 표시 파일을 읽을 수 없어 확인 링크를 받지 않습니다: {}", e.getClass()
                        .getSimpleName());
                return Optional.of(UNREADABLE_ROUND);
            }
            return Optional.empty();
        }
    }
}
