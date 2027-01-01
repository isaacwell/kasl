package org.example.demo.clubroom;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임방의 출입 번호. DB와 백업을 본 사람이 문을 열 수 없도록 암호화해 저장한다. 다시 읽어 보여 주는 값이라 해시로 저장할 수 없다.
 */
public class ClubRoomCodes {

    static final String TABLE = "site.club_room_code";

    private static final String SEALED = "code_sealed";

    private static final String SEALED_COLUMN = TABLE + "." + SEALED;

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private static final Pattern CODE = Pattern.compile("[0-9]{4,8}");

    private final JdbcClient jdbcClient;

    private final Sealer sealer;

    private final Settings settings;

    private final Clock clock;

    ClubRoomCodes(JdbcClient jdbcClient, Sealer sealer, Settings settings, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.sealer = sealer;
        this.settings = settings;
        this.clock = clock;
    }

    /** 이 기능의 암호화 도구. 둘째 인자는 키의 용도 이름이고, 그 뒤에 암호화한 값을 저장하는 열을 모두 적는다. */
    static Sealer sealer(ServerKeys keys) {
        return new Sealer(keys, "site.club-room.code", SEALED_COLUMN);
    }

    /** 마스터 키를 변경하면 새 키로 다시 암호화할 대상. 등록하지 않으면 앱이 시작하지 않는다. */
    static RekeyTarget rekeyTarget(Sealer sealer, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        return SealedColumn.of(sealer, "site.club-room.rekey")
                .column(TABLE, SEALED)
                .key("id")
                // 암호화할 때와 같은 값이어야 한다. 다르면 다시 암호화하지 못하고, 예전 키를 지울 때 값을 잃는다
                .context(row -> context(String.valueOf(row.get("id"))))
                .build(jdbcClient, transactionManager);
    }

    /** 암호화한 값이 놓인 행. 다른 행에 옮겨 붙인 값은 복호화되지 않는다. */
    private static String context(String id) {
        return "club-room-code:" + id;
    }

    /**
     * 출입 번호를 등록한다.
     *
     * @param startsOn
     *            사용을 시작하는 날
     * @param endsOn
     *            사용할 수 있는 마지막 날
     * @param code
     *            숫자 4~8자리
     * @throws InvalidInputException
     *             번호의 형식이나 기간이 맞지 않을 때
     */
    @Transactional
    public void register(LocalDate startsOn, LocalDate endsOn, String code) {
        if (!CODE.matcher(code)
                .matches()) {
            throw InvalidInputException.of("code", "site.club-room.error.code");
        }
        if (endsOn.isBefore(startsOn)) {
            throw InvalidInputException.of("endsOn", "site.club-room.error.ends-on");
        }
        // 행의 id가 암호화에 들어가므로 저장하기 전에 정한다
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                INSERT INTO site.club_room_code (id, starts_on, ends_on, code_sealed)
                VALUES (:id, :startsOn, :endsOn, :sealed)
                """)
                .param("id", id)
                .param("startsOn", startsOn)
                .param("endsOn", endsOn)
                .param("sealed", sealer.seal(SEALED_COLUMN, context(id.toString()), code))
                .update();
    }

    /**
     * 오늘 사용하는 출입 번호.
     *
     * @return 등록하지 않았거나 복호화하지 못하면 빈 값
     */
    @Transactional(readOnly = true)
    public Optional<String> current() {
        return jdbcClient.sql("""
                SELECT id, code_sealed FROM site.club_room_code
                 WHERE starts_on <= :today AND ends_on >= :today
                 ORDER BY starts_on DESC, id
                 LIMIT 1
                """)
                .param("today", today())
                .query((result, rowNumber) -> sealer.open(context(result.getString("id")), result.getString(SEALED)))
                .optional()
                .flatMap(opened -> opened);
    }

    /**
     * 사용 기간이 끝나고 설정한 날 수가 지난 출입 번호를 삭제한다.
     *
     * @return 삭제한 수
     */
    @Transactional
    public int deleteExpired() {
        return jdbcClient.sql("DELETE FROM site.club_room_code WHERE ends_on < :limit")
                .param("limit", today().minusDays(settings.get(ClubRoomSettings.CODE_KEEP_DAYS)))
                .update();
    }

    /** 한국 시간의 오늘. */
    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), KOREA);
    }
}
