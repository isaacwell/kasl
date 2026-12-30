package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.legal.ChildProtectionFacility;
import dev.isaacwell.kasl.legal.ProviderAnswersConflict;
import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SiteLegalProfile;
import dev.isaacwell.kasl.legal.SiteSales;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 앱이 일반(웹) 모드로 시작하면 설정 파일의 운영 주체의 법적 성격을 마지막으로 적용한 답({@code kasl.legal_profile_applied})과 비교한다.
 *
 * <ul>
 * <li>처음이면 행을 만들기만 한다(감사 기록과 알림 없음).
 * <li>다르면 옛 답과 새 답을 감사 로그({@code legal.profile.change})에 남기고 행을 고친다.
 * </ul>
 * 부가통신사업(질문 4)이 {@code yes}이거나 영리({@code commercial})인데 질문 6이 {@code not-provider}면 정보통신망법 제2조 ① 3호와 어긋난다고(영리만이면 어긋날 수
 * 있다고) 시작 로그에 경고한다(막지는 않는다). 어긋난 데이터(형소법 보전 보류, 민감정보 동의가 없는 회원)는 고치지 않는다: 각 영역의 점검 알림이 지금 상태를 보고 알린다. 처리방침의 "갱신 필요"는
 * 처리방침 사실이 맡는다.
 */
public class LegalProfileRecorder implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger LOG = LoggerFactory.getLogger(LegalProfileRecorder.class);

    private static final String ACTOR_NAME = "legal-profile";

    /** 적용한 답의 항목(질문 1~7과 판매의 순서). 감사 기록의 detail에 이 순서로 넣는다. */
    private static final List<String> KEYS = List.of("organization", "child", "sensitive", "telecom", "damage",
            "ciso", "preventive", "sales", "buyers", "recurring");

    /** 팔지 않는 사이트의 "주문할 수 있는 사람". */
    private static final String NOT_SELLING = "none";

    private final SiteLegalProfile profile;

    private final JdbcClient jdbc;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param profile
     *            설정 파일의 답
     * @param jdbc
     *            DB
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            비교와 기록을 한 번에 하는 트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public LegalProfileRecorder(SiteLegalProfile profile, JdbcClient jdbc, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.profile = profile;
        this.jdbc = jdbc;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        ProviderAnswersConflict conflict = profile.providerAnswersConflict();
        if (conflict == ProviderAnswersConflict.TELECOM) {
            LOG.warn("kasl.legal.telecom-business가 yes(부가통신사업자)인데 kasl.legal.ciso가 not-provider(정보통신서비스 제공자 아님)입니다. "
                    + "전기통신사업자는 정보통신서비스 제공자이고(정보통신망법 제2조 ① 3호), 신고가 면제된 부가통신사업자도 전기통신사업자입니다"
                    + "(전기통신사업법 제2조 8호). 두 답이 함께 맞을 수 없으니 질문 4와 질문 6의 답을 다시 확인하고, 부가통신사업자가 맞으면 "
                    + "kasl.legal.ciso를 designate나 report로 고치세요(점검 알림).");
        } else if (conflict == ProviderAnswersConflict.COMMERCIAL) {
            LOG.warn("kasl.legal.organization-type이 commercial(영리)인데 kasl.legal.ciso가 not-provider입니다. 영리를 목적으로 정보를 "
                    + "제공하거나 매개하면 정보통신서비스 제공자이고(정보통신망법 제2조 ① 3호) 정보보호 최고책임자를 지정해야 합니다(제45조의3 ①). "
                    + "자본금 1억원 이하·소기업 등은 신고만 면제되고(시행령 제36조의7 ②) 신고하지 않으면 대표자가 최고책임자입니다(③). "
                    + "정보통신서비스 제공자가 아님이 확인되었으면 그대로 두고, 아니면 designate나 report로 고치세요(점검 알림).");
        }
        if (profile.nonprofitSales()) {
            LOG.info("kasl.legal.organization-type이 nonprofit(민간 비영리)인데 kasl.legal.sales.kinds에 파는 것이 있습니다. 비영리 단체도 "
                    + "판매를 업으로 하면 전자상거래법이 적용됩니다(제2조 3호). 영리를 목적으로 정보를 제공하면 정보통신서비스 제공자일 수 "
                    + "있으니(정보통신망법 제2조 ① 3호) kasl.legal.telecom-business(질문 4)와 kasl.legal.ciso(질문 6)의 답을 다시 확인하세요.");
        }
        record();
    }

    /**
     * 설정 파일의 답을 마지막으로 적용한 답과 비교해 적는다.
     *
     * @return 감사 로그에 바뀐 것을 남겼으면 참
     */
    public boolean record() {
        Map<String, String> next = values(profile);
        Boolean changed = transaction.execute(status -> {
            Optional<Map<String, String>> applied = applied();
            Timestamp now = Timestamp.from(clock.instant());
            if (applied.isEmpty()) {
                jdbc.sql("""
                        INSERT INTO kasl.legal_profile_applied (organization_type, child_protection_facilities,
                            sensitive_membership, telecom_business, damage_guarantee, ciso, preventive_measure_operator,
                            sales_kinds, sales_buyers, sales_recurring, applied_at)
                        VALUES (:organization, :child, :sensitive, :telecom, :damage, :ciso, :preventive, :sales,
                            :buyers, :recurring, :now)
                        """)
                        .params(next)
                        .param("now", now)
                        .update();
                LOG.info("운영 주체의 법적 성격을 처음 적었습니다: {}", next);
                return false;
            }
            Map<String, String> before = applied.get();
            if (before.equals(next)) {
                return false;
            }
            jdbc.sql("""
                    UPDATE kasl.legal_profile_applied SET organization_type = :organization,
                        child_protection_facilities = :child, sensitive_membership = :sensitive,
                        telecom_business = :telecom, damage_guarantee = :damage, ciso = :ciso,
                        preventive_measure_operator = :preventive, sales_kinds = :sales,
                        sales_buyers = :buyers, sales_recurring = :recurring, applied_at = :now
                    """)
                    .params(next)
                    .param("now", now)
                    .update();
            AuditEntry.Builder entry = entry(LegalAuditAction.PROFILE_CHANGE);
            for (String key : KEYS) {
                entry.detail(detailName(key), next.get(key))
                        .detail(detailName(key) + "_before", before.get(key));
            }
            auditLog.record(entry.build());
            LOG.warn("운영 주체의 법적 성격이 바뀌었습니다: {} → {}. 이미 쌓인 데이터와 보류를 검토해야 합니다(점검 알림)", before, next);
            return true;
        });
        return Boolean.TRUE.equals(changed);
    }

    private static AuditEntry.Builder entry(LegalAuditAction action) {
        return AuditEntry.builder(action)
                .actor(AuditActor.system(ACTOR_NAME))
                .channel(AuditChannel.SYSTEM)
                .target("legal-profile", null);
    }

    private Optional<Map<String, String>> applied() {
        return jdbc.sql("""
                SELECT organization_type, child_protection_facilities, sensitive_membership, telecom_business,
                    damage_guarantee, ciso, preventive_measure_operator, sales_kinds, sales_buyers, sales_recurring
                FROM kasl.legal_profile_applied
                """)
                .query((rs, rowNum) -> Map.of("organization", rs.getString(1), "child", rs.getString(2), "sensitive",
                        rs.getString(3), "telecom", rs.getString(4), "damage", rs.getString(5), "ciso", rs.getString(6),
                        "preventive", rs.getString(7), "sales", rs.getString(8), "buyers", rs.getString(9),
                        "recurring", rs.getString(10)))
                .optional();
    }

    private static Map<String, String> values(SiteLegalProfile profile) {
        SiteSales sales = profile.sales();
        SalesBuyers buyers = sales.buyers();
        return Map.of("organization", profile.organizationType()
                .code(), "child",
                profile.childProtectionFacilities()
                        .stream()
                        .map(LegalProfileRecorder::code)
                        .collect(Collectors.joining(",")),
                "sensitive", code(profile.sensitiveMembership()
                        .name()),
                "telecom", code(profile.telecomBusiness()
                        .name()),
                "damage", code(profile.damageGuarantee()
                        .name()),
                "ciso", code(profile.ciso()
                        .name()),
                "preventive", code(profile.preventiveMeasureOperator()
                        .name()),
                "sales", sales.kindCodes(), "buyers", buyers == null ? NOT_SELLING : buyers.code(), "recurring",
                sales.recurring()
                        .code());
    }

    private static String code(ChildProtectionFacility facility) {
        return code(facility.name());
    }

    private static String code(String name) {
        return name.toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    private static String detailName(String key) {
        return switch (key) {
            case "organization" -> "organization_type";
            case "child" -> "child_protection_facilities";
            case "sensitive" -> "sensitive_membership";
            case "telecom" -> "telecom_business";
            case "damage" -> "damage_guarantee";
            case "preventive" -> "preventive_measure_operator";
            case "sales" -> "sales_kinds";
            case "buyers" -> "sales_buyers";
            case "recurring" -> "sales_recurring";
            default -> "ciso";
        };
    }
}
