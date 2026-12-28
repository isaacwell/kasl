package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.AiAssistKind;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link AiAssistance}의 구현({@code kasl.ai_assist}).
 */
public class DefaultAiAssistance implements AiAssistance {

    private final JdbcClient jdbcClient;

    private final Clock clock;

    private final boolean discloseWriting;

    private final boolean discloseTranslation;

    /**
     * 만든다.
     *
     * @param discloseWriting
     *            작성 보조 글을 공개 응답에 표시한다({@code kasl.ai.disclose-writing}, 기본 끔)
     * @param discloseTranslation
     *            AI 번역 글을 공개 응답에 표시한다({@code kasl.ai.disclose-translation}, 기본 끔)
     */
    public DefaultAiAssistance(JdbcClient jdbcClient, Clock clock, boolean discloseWriting,
            boolean discloseTranslation) {
        this.jdbcClient = jdbcClient;
        this.clock = clock;
        this.discloseWriting = discloseWriting;
        this.discloseTranslation = discloseTranslation;
    }

    @Override
    public void mark(Owner owner, AiAssistKind kind) {
        // AI 번역으로 기록된 글은 작성 보조로 낮추지 않는다(공개 표시가 사라지지 않게).
        jdbcClient.sql("""
                INSERT INTO kasl.ai_assist AS a (owner_type, owner_id, kind, marked_at)
                VALUES (:type, :id, :kind, :now)
                ON CONFLICT (owner_type, owner_id) DO UPDATE
                   SET kind = EXCLUDED.kind, marked_at = EXCLUDED.marked_at
                 WHERE a.kind <> 'TRANSLATION' OR EXCLUDED.kind = 'TRANSLATION'
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .param("kind", kind.name())
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    @Override
    public Optional<AiAssistKind> find(Owner owner) {
        return jdbcClient.sql("SELECT kind FROM kasl.ai_assist WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .query((result, rowNumber) -> AiAssistKind.valueOf(result.getString(1)))
                .optional();
    }

    @Override
    public void clear(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.ai_assist WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .update();
    }

    @Override
    public Map<Long, AiAssistKind> findAll(String ownerType, Collection<Long> ids) {
        Map<Long, AiAssistKind> found = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return found;
        }
        jdbcClient.sql("SELECT owner_id, kind FROM kasl.ai_assist WHERE owner_type = :type AND owner_id IN (:ids)")
                .param("type", ownerType)
                .param("ids", ids)
                .query((result, rowNumber) -> {
                    found.put(result.getLong(1), AiAssistKind.valueOf(result.getString(2)));
                    return 0;
                })
                .list();
        return found;
    }

    @Override
    public Optional<AiAssistKind> publicLabel(Owner owner) {
        return find(owner).filter(kind -> kind == AiAssistKind.TRANSLATION ? discloseTranslation : discloseWriting);
    }

    @Override
    public void clearWriting(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.ai_assist WHERE owner_type = :type AND owner_id = :id AND kind = 'WRITING'")
                .param("type", owner.type())
                .param("id", owner.id())
                .update();
    }
}
