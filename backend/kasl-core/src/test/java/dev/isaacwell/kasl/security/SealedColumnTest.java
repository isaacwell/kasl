package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.test.KaslPostgres;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * 잠근 값이 든 열을 지금 마스터 키로 다시 잠그는 {@link SealedColumn}. 실제 PostgreSQL의 빈 DB에 견본 테이블을 만들어 본다.
 */
class SealedColumnTest {

    private static final String OLDER = "test-master-value-not-a-real-secret-0000";

    private static final String OLD = "test-master-value-not-a-real-secret-0001";

    private static final String NEW = "test-master-value-not-a-real-secret-0002";

    private static final String PURPOSE = "kasl.test.column";

    private static final DataSource DATA_SOURCE = KaslPostgres.shared()
            .createEmptyDatabase()
            .superuserDataSource();

    private static final JdbcClient DB = JdbcClient.create(DATA_SOURCE);

    @BeforeEach
    void createTables() {
        DB.sql("DROP TABLE IF EXISTS sample, sample_pair")
                .update();
        DB.sql("CREATE TABLE sample (id bigint PRIMARY KEY, sealed text)")
                .update();
        DB.sql("CREATE TABLE sample_pair (request_id bigint, kind text, batch uuid, sealed text NOT NULL,"
                + " PRIMARY KEY (request_id, kind))")
                .update();
    }

    private static final String SAMPLE = "public.sample.sealed";

    private static final String PAIR = "public.sample_pair.sealed";

    private static Sealer sealer(String master, String... previous) {
        return new Sealer(new ServerKeys(master, List.of(previous)), PURPOSE, SAMPLE, PAIR);
    }

    private static RekeyTarget target(Sealer sealer) {
        return target(sealer, row -> "sample:" + row.get("id"));
    }

    private static RekeyTarget target(Sealer sealer, Function<Map<String, Object>, String> context) {
        return SealedColumn.of(sealer, "kasl.test.sample")
                .column("public.sample", "sealed")
                .context(context)
                .build(DB, new DataSourceTransactionManager(DATA_SOURCE));
    }

    private static void insert(long id, String sealed) {
        DB.sql("INSERT INTO sample (id, sealed) VALUES (:id, :sealed)")
                .param("id", id)
                .param("sealed", sealed)
                .update();
    }

    /** 예전 키로 잠근 행을 from부터 to까지 넣는다. */
    private static void insertOld(int from, int to) {
        for (long id = from; id <= to; id++) {
            insert(id, sealer(OLD).seal(SAMPLE, "sample:" + id, "내용 " + id));
        }
    }

    private static String stored(long id) {
        return DB.sql("SELECT sealed FROM sample WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    private static String id(String master) {
        return ServerKeys.keyIdOf(master);
    }

    @Nested
    @DisplayName("rekey 테스트")
    class RekeyTest {

        @Test
        @DisplayName("한 묶음(200행)보다 많은 예전 키의 값을 모두 지금 키로 옮기고, 예전 키 없이 풀린다")
        void rekey_moreThanOneBatch_movesAll() {
            // Given
            insertOld(1, 450);
            insert(451, sealer(NEW).seal(SAMPLE, "sample:451", "새 내용"));
            String untouched = stored(451);
            RekeyTarget target = target(sealer(NEW, OLD));

            // When
            RekeyResult result = target.rekey(20_000);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(450, 0));
            assertThat(target.countByKeyId()).isEqualTo(Map.of(id(NEW), 451L));
            assertThat(stored(451)).isEqualTo(untouched);
            assertThat(sealer(NEW).open("sample:450", stored(450))).contains("내용 450");
        }

        @Test
        @DisplayName("중간에 멈춰도(상한까지만 옮겨도) 다음 실행이 남은 것만 옮긴다")
        void rekey_stoppedHalfway_resumes() {
            // Given
            insertOld(1, 30);
            RekeyTarget target = target(sealer(NEW, OLD));

            // When
            RekeyResult first = target.rekey(12);
            Map<String, Long> halfway = target.countByKeyId();
            String moved = stored(1);
            RekeyResult second = target.rekey(20_000);

            // Then
            assertThat(first).isEqualTo(new RekeyResult(12, 0));
            assertThat(halfway).isEqualTo(Map.of(id(NEW), 12L, id(OLD), 18L));
            assertThat(second).isEqualTo(new RekeyResult(18, 0));
            assertThat(stored(1)).isEqualTo(moved);
        }

        @Test
        @DisplayName("연달아 변경해 예전 키가 둘이면 두 키의 값을 모두 지금 키로 옮긴다")
        void rekey_twoPreviousKeys_movesBoth() {
            // Given
            insert(1, sealer(OLDER).seal(SAMPLE, "sample:1", "처음 키"));
            insert(2, sealer(OLD).seal(SAMPLE, "sample:2", "둘째 키"));
            RekeyTarget target = target(sealer(NEW, OLDER, OLD));

            // When
            target.rekey(20_000);

            // Then
            assertThat(target.countByKeyId()).isEqualTo(Map.of(id(NEW), 2L));
            assertThat(sealer(NEW).open("sample:1", stored(1))).contains("처음 키");
            assertThat(sealer(NEW).open("sample:2", stored(2))).contains("둘째 키");
        }

        @Test
        @DisplayName("설정에 없는 키의 값, 깨진 값, 잠근 값의 모양이 아닌 값은 그대로 두고 나머지를 옮긴다")
        void rekey_unopenableValues_areKeptAndCounted() {
            // Given
            insert(1, sealer(OLD).seal(SAMPLE, "sample:999", "다른 자리의 값"));
            insert(2, sealer(OLDER).seal(SAMPLE, "sample:2", "설정에 없는 키"));
            insert(3, "모양이 다른 값");
            DB.sql("INSERT INTO sample (id) VALUES (4)")
                    .update();
            insertOld(5, 6);
            List<String> before = List.of(stored(1), stored(2), stored(3));
            RekeyTarget target = target(sealer(NEW, OLD));

            // When
            RekeyResult result = target.rekey(20_000);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(2, 1));
            assertThat(List.of(stored(1), stored(2), stored(3))).isEqualTo(before);
            assertThat(target.countByKeyId()).isEqualTo(Map.of(id(NEW), 2L, id(OLD), 1L, id(OLDER), 1L, "", 1L));
        }

        @Test
        @DisplayName("열리지 않는 값이 상한보다 많이 앞에 있어도 뒤의 값을 옮긴다")
        void rekey_manyUnopenable_doesNotStarve() {
            // Given
            for (long id = 1; id <= 5; id++) {
                insert(id, sealer(OLD).seal(SAMPLE, "sample:other", "다른 자리의 값"));
            }
            insertOld(6, 6);

            // When
            RekeyResult result = target(sealer(NEW, OLD)).rekey(2);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(1, 5));
        }

        @Test
        @DisplayName("다른 요청이 고치는 중인 행은 기다리지 않고 건너뛰어 그 요청의 값이 남고, 다음 실행이 옮긴다")
        void rekey_rowLockedByOtherRequest_isSkippedThenMoved() throws SQLException {
            // Given
            insertOld(1, 3);
            RekeyTarget target = target(sealer(NEW, OLD));
            String changed = sealer(OLD).seal(SAMPLE, "sample:2", "그 사이에 고친 내용");
            RekeyResult during;

            // When
            try (Connection other = DATA_SOURCE.getConnection()) {
                other.setAutoCommit(false);
                try (PreparedStatement update = other.prepareStatement("UPDATE sample SET sealed = ? WHERE id = 2")) {
                    update.setString(1, changed);
                    update.executeUpdate();
                }
                during = target.rekey(20_000);
                other.commit();
            }
            String afterFirst = stored(2);
            RekeyResult next = target.rekey(20_000);

            // Then
            assertThat(during).isEqualTo(new RekeyResult(2, 0));
            assertThat(afterFirst).isEqualTo(changed);
            assertThat(next).isEqualTo(new RekeyResult(1, 0));
            assertThat(sealer(NEW).open("sample:2", stored(2))).contains("그 사이에 고친 내용");
        }

        @Test
        @DisplayName("읽은 뒤 적기 전에 값이 달라졌으면 덮어쓰지 않는다")
        void rekey_valueChangedAfterRead_isNotOverwritten() {
            // Given
            insertOld(1, 1);
            String changed = sealer(NEW).seal(SAMPLE, "sample:1", "그 사이에 고친 내용");
            // 자리를 만드는 때(읽은 뒤, 적기 전)에 같은 트랜잭션에서 값을 바꾼다: 행이 잠겨 있어 다른 연결로는 이 순서를 만들 수 없다
            DataSourceTransactionManager transactions = new DataSourceTransactionManager(DATA_SOURCE);
            RekeyTarget target = SealedColumn.of(sealer(NEW, OLD), "kasl.test.sample")
                    .column("public.sample", "sealed")
                    .context(row -> {
                        DB.sql("UPDATE sample SET sealed = :changed WHERE id = 1")
                                .param("changed", changed)
                                .update();
                        return "sample:" + row.get("id");
                    })
                    .build(DB, transactions);

            // When
            RekeyResult result = target.rekey(20_000);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(0, 0));
            assertThat(stored(1)).isEqualTo(changed);
        }

        @Test
        @DisplayName("기본 키가 둘이고 자리에 다른 열이 필요한 테이블도 여러 묶음에 걸쳐 옮긴다")
        void rekey_compositeKeyAndContextColumn_movesAll() {
            // Given
            UUID batch = UUID.randomUUID();
            for (int request = 1; request <= 150; request++) {
                for (String kind : List.of("CLAIMANT", "RESTORER")) {
                    DB.sql("INSERT INTO sample_pair VALUES (:request, :kind, :batch, :sealed)")
                            .param("request", request)
                            .param("kind", kind)
                            .param("batch", batch)
                            .param("sealed", sealer(OLD).seal(PAIR, request + ":" + kind + ":" + batch, "내용"))
                            .update();
                }
            }
            RekeyTarget target = SealedColumn.of(sealer(NEW, OLD), "kasl.test.sample")
                    .column("public.sample_pair", "sealed")
                    .key("request_id", "kind")
                    .contextColumns("batch")
                    .context(row -> row.get("request_id") + ":" + row.get("kind") + ":" + row.get("batch"))
                    .build(DB, new DataSourceTransactionManager(DATA_SOURCE));

            // When
            RekeyResult result = target.rekey(20_000);

            // Then
            assertThat(result).isEqualTo(new RekeyResult(300, 0));
            assertThat(target.countByKeyId()).isEqualTo(Map.of(id(NEW), 300L));
        }
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("SQL에 그대로 들어가는 테이블·열 이름의 모양이 틀리면 거부한다")
        void build_badIdentifier_throws() {
            // Given
            SealedColumn.Builder builder = SealedColumn.of(sealer(NEW), "kasl.test.sample");

            // When & Then
            assertThatThrownBy(() -> builder.column("public.sample; DROP TABLE sample", "sealed")).isInstanceOf(
                    IllegalArgumentException.class);
            assertThatThrownBy(() -> builder.column("public.sample", "sealed = ''")).isInstanceOf(
                    IllegalArgumentException.class);
            assertThatThrownBy(() -> builder.key("id, 1")).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Sealer를 만들 때 적지 않은 열이면 거부한다")
        void build_columnNotDeclaredInSealer_throws() {
            // Given
            SealedColumn.Builder builder = SealedColumn.of(sealer(NEW), "kasl.test.sample")
                    .column("public.sample", "other")
                    .context(row -> "sample:" + row.get("id"));

            // When & Then
            assertThatThrownBy(() -> builder.build(DB, new DataSourceTransactionManager(DATA_SOURCE))).isInstanceOf(
                    IllegalArgumentException.class)
                    .hasMessageContaining("public.sample.other");
        }
    }
}
