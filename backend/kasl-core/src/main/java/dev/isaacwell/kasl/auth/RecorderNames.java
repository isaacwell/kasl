package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.auth.internal.AdminDisplayNames;
import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 기록의 처리자 칸(화면에 보이는 {@code *_by_name})에 남길 이름. 관리자이면 그 시점의 표시 이름(예: "김철수")을, 아니면 행위자 이름을 쓴다. 점검 기록(교육·이행 점검)처럼 기록할 때의
 * 표시 이름을 함께 남겨, 계정을 지우거나 이름을 바꿔도 그때 누가 했는지 보이게 한다.
 * <p>
 * 감사 로그의 행위자 이름은 계정을 가리키므로 여기를 쓰지 않고 로그인 아이디({@link AuditActor#name()})를 그대로 남긴다.
 */
@ModuleApi
public final class RecorderNames {

    private RecorderNames() {
    }

    /** 처리자 칸에 남길 이름. 관리자의 표시 이름이 없거나 비었으면 {@link #actorName(AuditActor)}. */
    public static String recorderName(JdbcClient jdbcClient, AuditActor actor) {
        Long id = actor.type() == AuditActorType.ADMIN ? actor.id() : null;
        if (id != null) {
            String displayName = AdminDisplayNames.find(jdbcClient, id);
            if (displayName != null && !displayName.isBlank()) {
                return displayName;
            }
        }
        return actorName(actor);
    }

    /** 행위자 이름. 이름이 없으면 종류(예: {@code system}). */
    public static String actorName(AuditActor actor) {
        String name = actor.name();
        return name == null || name.isBlank()
                ? actor.type()
                        .name()
                        .toLowerCase(Locale.ROOT)
                : name;
    }
}
