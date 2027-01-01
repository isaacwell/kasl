package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditActorType;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * 지금 처리하는 사람. 주문의 열({@code placed_by}, {@code voided_by} 등)에는 이름 없이 종류와 번호만 저장한다(예: {@code admin:3}, {@code member:42},
 * {@code system}).
 */
public class OrderActors {

    private final Supplier<Stream<AuditActorProvider>> providers;

    /**
     * @param providers
     *            로그인한 사람을 아는 빈
     */
    public OrderActors(Supplier<Stream<AuditActorProvider>> providers) {
        this.providers = providers;
    }

    /** 지금 요청한 사람. 요청이 아니면(예약 작업) {@code system}이다. */
    public String current() {
        return providers.get()
                .map(AuditActorProvider::currentActor)
                .filter(actor -> actor != null)
                .findFirst()
                .map(OrderActors::reference)
                .orElse("system");
    }

    /** 구매자인 회원. */
    public static String member(long memberId) {
        return "member:" + memberId;
    }

    private static String reference(AuditActor actor) {
        String type = actor.type() == AuditActorType.SYSTEM
                ? "system"
                : actor.type()
                        .name()
                        .toLowerCase(Locale.ROOT);
        return actor.id() == null ? type : type + ":" + actor.id();
    }
}
