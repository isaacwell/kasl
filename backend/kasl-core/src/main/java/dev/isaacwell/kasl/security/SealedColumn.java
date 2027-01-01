package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.security.internal.SealedColumnRows;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link Sealer}로 잠근 값이 든 열 하나를 다시 잠글 대상으로 만든다.
 *
 * <pre>{@code
 * Sealer sealer = new Sealer(keys, "example.applicant.contact", "site.applicant.contact_sealed");
 * SealedColumn.of(sealer, "example.rekey.target.applicant-contact")
 *         .column("site.applicant", "contact_sealed")
 *         .key("id")
 *         .context(row -> "applicant-contact:" + row.get("id"))
 *         .build(jdbcClient, transactionManager)
 * }</pre>
 *
 * <p>
 * 다시 잠글 때는 {@value #BATCH}행씩 트랜잭션 하나로 묶는다. 다른 요청이 잠근 행은 기다리지 않고 건너뛴다(다음 실행이 다시 본다): 서로 기다리며 맞물리지 않는다. 읽은 값이 그대로일 때만 고쳐
 * 적는다.
 */
public final class SealedColumn implements RekeyTarget {

    static final int BATCH = 200;

    /** SQL에 그대로 들어가는 이름의 모양. */
    private static final Pattern TABLE = Pattern.compile("[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*");

    private static final Pattern COLUMN = Pattern.compile("[a-z][a-z0-9_]*");

    private final Sealer sealer;

    private final String nameKey;

    private final String column;

    private final SealedColumnRows rows;

    private final Function<Map<String, Object>, String> context;

    private final TransactionTemplate transaction;

    private SealedColumn(Builder builder, JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        this.sealer = builder.sealer;
        this.nameKey = builder.nameKey;
        this.context = Objects.requireNonNull(builder.context, "context");
        Set<String> selected = new LinkedHashSet<>(builder.keys);
        selected.addAll(builder.contextColumns);
        String table = Objects.requireNonNull(builder.table, "table");
        String name = Objects.requireNonNull(builder.column, "column");
        this.column = table + "." + name;
        if (!sealer.columns()
                .contains(column)) {
            throw new IllegalArgumentException("Sealer(용도 " + sealer.purpose() + ")를 만들 때 지정하지 않은 열입니다: " + column);
        }
        this.rows = new SealedColumnRows(jdbcClient, table, name, builder.keys, List.copyOf(selected));
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 대상을 만들기 시작한다.
     *
     * @param sealer
     *            그 열을 잠그는 것
     * @param nameKey
     *            로그·알림에 보이는 이름의 메시지 키({@link RekeyTarget#nameKey})
     */
    public static Builder of(Sealer sealer, String nameKey) {
        return new Builder(sealer, nameKey);
    }

    @Override
    public String purpose() {
        return sealer.purpose();
    }

    @Override
    public String column() {
        return column;
    }

    @Override
    public String nameKey() {
        return nameKey;
    }

    @Override
    public Map<String, Long> countByKeyId() {
        return rows.countByKeyId();
    }

    @Override
    public RekeyResult rekey(int maxRows) {
        List<String> previous = sealer.previousKeyIds()
                .stream()
                .map(Sealer::prefix)
                .toList();
        int resealed = 0;
        int unopenable = 0;
        Map<String, Object> after = null;
        while (!previous.isEmpty() && resealed < maxRows) {
            Map<String, Object> from = after;
            int limit = Math.min(BATCH, maxRows - resealed);
            Batch batch = Objects.requireNonNull(transaction.execute(status -> rekeyBatch(previous, from, limit)));
            resealed += batch.resealed;
            unopenable += batch.unopenable;
            after = batch.last;
            if (after == null) {
                break;
            }
        }
        return new RekeyResult(resealed, unopenable);
    }

    private Batch rekeyBatch(List<String> previousPrefixes, @Nullable Map<String, Object> after, int limit) {
        List<SealedColumnRows.Row> found = rows.lockNext(previousPrefixes, after, limit);
        int resealed = 0;
        int unopenable = 0;
        for (SealedColumnRows.Row row : found) {
            String fresh = sealer.reseal(context.apply(row.values()), row.sealed())
                    .orElse(null);
            if (fresh == null) {
                unopenable++;
            } else {
                resealed += rows.replace(row, fresh);
            }
        }
        return new Batch(resealed, unopenable, found.isEmpty()
                ? null
                : found.getLast()
                        .values());
    }

    /** 한 묶음의 결과. last는 마지막으로 본 행이고, 볼 행이 없었으면 null이다. */
    private record Batch(int resealed, int unopenable, @Nullable Map<String, Object> last) {
    }

    /**
     * {@link SealedColumn}을 만드는 도구.
     */
    public static final class Builder {

        private final Sealer sealer;

        private final String nameKey;

        private @Nullable String table;

        private @Nullable String column;

        private List<String> keys = List.of("id");

        private List<String> contextColumns = List.of();

        private @Nullable Function<Map<String, Object>, String> context;

        private Builder(Sealer sealer, String nameKey) {
            this.sealer = sealer;
            this.nameKey = nameKey;
        }

        /**
         * 잠근 값이 든 열. {@link Sealer}를 만들 때 적은 열이어야 한다.
         *
         * @param tableName
         *            테이블(스키마를 붙인 이름. 예: {@code site.applicant})
         * @param columnName
         *            열({@code text}). 비어 있는({@code NULL}) 행은 보지 않는다
         */
        public Builder column(String tableName, String columnName) {
            this.table = require(TABLE, tableName);
            this.column = require(COLUMN, columnName);
            return this;
        }

        /**
         * 기본 키의 열. 정하지 않으면 {@code id}다.
         */
        public Builder key(String... columns) {
            if (columns.length == 0) {
                throw new IllegalArgumentException("기본 키의 열이 하나 이상 있어야 합니다");
            }
            this.keys = requireAll(columns);
            return this;
        }

        /**
         * 자리를 만드는 데 기본 키 말고 더 필요한 열.
         */
        public Builder contextColumns(String... columns) {
            this.contextColumns = requireAll(columns);
            return this;
        }

        /**
         * 잠글 때 {@link Sealer#seal}에 준 자리를 행의 값(기본 키와 {@link #contextColumns}의 열)에서 만든다. 잠글 때와 한 글자라도 다르면 풀리지 않는다.
         */
        public Builder context(Function<Map<String, Object>, String> contextOfRow) {
            this.context = contextOfRow;
            return this;
        }

        /**
         * 대상을 만든다.
         *
         * @throws IllegalArgumentException
         *             {@link Sealer}를 만들 때 적지 않은 열일 때
         */
        public RekeyTarget build(JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
            return new SealedColumn(this, jdbcClient, transactionManager);
        }

        private static List<String> requireAll(String... columns) {
            for (String name : columns) {
                require(COLUMN, name);
            }
            return List.of(columns);
        }

        private static String require(Pattern pattern, String name) {
            if (!pattern.matcher(name)
                    .matches()) {
                throw new IllegalArgumentException("테이블이나 열의 이름이 맞지 않습니다: " + name);
            }
            return name;
        }
    }
}
