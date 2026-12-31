package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.retention.internal.RetentionTableCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 실제 DB의 테이블 목록과 테이블의 보관 성격 선언({@link RetentionTables})을 맞춰 본다. 웹 앱 모드의 시작, {@code kasl-test}의 도우미, 사이트의 시작 계약
 * 테스트({@code SiteStartupTest})가 부른다.
 *
 * <p>
 * 보는 범위는 {@code kasl}(코어·모듈), {@code kasl_audit}(감사), {@code site}(사이트), {@code kasl_retained}(보존 사본) 스키마의 테이블이다(스키마
 * 변경의 이력 테이블과 파티션 조각은 뺀다). 코어의 테이블은 코어가 목록으로 스스로 선언한다({@link #coreDeclarations()}): 모듈의 테이블도 {@code kasl} 스키마에 있어 코어의
 * 것을 가려내야 하고, 코어가 새 테이블을 더하면 코어의 테스트가 이 목록과 어긋남을 잡는다. 콘텐츠 종류의 엔티티 테이블({@link ContentType#table()})은 자동으로 선언된 것으로 본다.
 *
 * <p>
 * DB의 스키마가 이 앱보다 새 버전이면(이전 버전의 앱으로 되돌렸거나 배포 중에 재부팅) 새 버전이 추가한 테이블의 선언이 이 앱에 없는 것이 당연하다. 이때만 선언 없는 테이블을 문제가 아니라 경고로
 * 나눈다({@link #check}). 다른 문제는 그대로 시작을 중단한다.
 *
 * <p>
 * 문제로 보는 것: 선언 없는 테이블, 선언했지만 없는 테이블(이름이 틀렸거나 스키마 변경 파일이 없다), 두 번 선언한 테이블, 빈으로 등록하지 않은 보류 종류·콘텐츠 종류를 가리킨 선언.
 */
@ModuleApi
public final class RetentionTableCheck {

    private static final String HOW = "테이블마다 RetentionTables 빈으로 보관 성격을 선언하세요: 기한이 지나거나 본인이 요청하면 행을 삭제하고 보류로 지켜야 하면 "
            + "RetentionTables.heldBy(보류 종류 빈, \"site.<테이블>\"), 콘텐츠 종류에 딸린 테이블이면 RetentionTables.contentOf(콘텐츠 종류, …), "
            + "보류할 개인정보·글이 없거나 일회성 데이터면 RetentionTables.notHeld(\"이유\", …). 자세한 것은 docs/recipes/modules.md "
            + "\"테이블의 보관 성격\"";

    private static final List<RetentionTables> CORE = List.of(
            RetentionTables.core("자동 삭제 보류와 영구 삭제 확인 장치 자신의 기록. 보류가 끝나고 남은 일이 없으면 마지막으로 고친 때부터 7일 뒤 "
                    + "코어의 매시 작업이 지운다",
                    List.of("kasl.retention_hold", "kasl.content_purge_hold")),
            // 보류 시점 사본
            RetentionTables.core(
                    "보류를 걸 때 뜬 사본(보존 스키마). 보류 자신의 기록이다: 해제하면 그 트랜잭션에서, 만료되면 코어의 매시 작업이 지운다. 보류를 묻지 않는다",
                    List.of("kasl_retained.hold_snapshot", "kasl_retained.hold_snapshot_file")),
            RetentionTables.core(
                    "탈퇴한 구매자의 거래 기록(보존 스키마). 물건이나 유료 서비스를 파는 사이트에서만 채운다. 법이 정한 기간이 지나면 매일 작업이 보류를 묻고 지운다",
                    List.of("kasl_retained.trade_record")),
            RetentionTables.core(
                    "코어가 보류 종류(form-submission, privacy-request, privacy-incident, privacy-provision)로 지키는 개인정보 "
                            + "기록과 그 딸린 표",
                    List.of("kasl.form_submission", "kasl.privacy_request", "kasl.privacy_request_content",
                            "kasl.privacy_request_withdrawn", "kasl.privacy_incident", "kasl.privacy_incident_notice",
                            "kasl.privacy_incident_notice_draft", "kasl.privacy_incident_form_recipient",
                            "kasl.privacy_provision",
                            "kasl.privacy_provision_scope", "kasl.privacy_provision_subject",
                            "kasl.privacy_request_subject", "kasl.privacy_request_unlisted_check",
                            "kasl.privacy_request_recipient_check")),
            RetentionTables.core(
                    "침해사고 기록. 정보주체의 개인정보를 입력하는 항목이 없다. 종결한 뒤 기록 보관 기간이 지나고 연결한 유출 사고가 남아 있지 않으면 매일 작업이 지운다",
                    List.of("kasl.intrusion_incident")),
            // 제공받는 자 목록
            RetentionTables.core(
                    "제공받는 자 목록. 정보주체가 아니라 약정 수준의 사실이다. 끝난 날 뒤 기록 보관 기간이 지나고 이어진 대장의 행이 없으면 매일 작업이 지운다",
                    List.of("kasl.privacy_recipient", "kasl.privacy_recipient_revision")),
            RetentionTables.core("글에 딸린 태그·조회수·파일. 글의 영구 삭제(코어의 영구 삭제 확인을 거친다)와 함께 정리한다",
                    List.of("kasl.content_tag", "kasl.view_count", "kasl.file", "kasl.file_link", "kasl.file_owner",
                            "kasl.file_variant", "kasl.file_vault", "kasl.file_og_job", "kasl.file_purge_job")),
            RetentionTables.core(
                    "감사 로그와 점검 기록. INSERT 전용이고 법정 기간이나 사이트가 고른 기간 뒤 kasl_audit의 파기 함수가 지운다. 보류를 묻지 않는다",
                    List.of("kasl_audit.access_review", "kasl_audit.account_review", "kasl_audit.account_review_item",
                            "kasl_audit.audit_check", "kasl_audit.audit_log", "kasl_audit.audit_seal",
                            "kasl_audit.dormant_account_keep", "kasl_audit.malware_scan_log",
                            "kasl_audit.plan_review", "kasl_audit.plan_review_item", "kasl_audit.plan_review_action",
                            "kasl_audit.privacy_training", "kasl_audit.privacy_training_attendee",
                            "kasl_audit.usage_notice", "kasl_audit.usage_notice_target",
                            "kasl_audit.scale_duty_check")),
            RetentionTables.core(
                    "외부 서버가 보낸 이벤트의 번호와 본문의 해시값. 같은 이벤트를 한 번만 처리하는 데만 사용하고 본문은 저장하지 않는다. "
                            + "보관 기간(기본 30일)이 지나면 매일 작업이 삭제한다",
                    List.of("kasl.inbound_event")),
            RetentionTables.core("관리자 계정·역할과 세션·토큰·로그인 기록, 요청 수 제한. 로그인하는 데만 쓰는 값이거나 일회성 데이터다",
                    List.of("kasl.admin_user", "kasl.admin_credential", "kasl.admin_recovery_code",
                            "kasl.admin_token", "kasl.admin_login_ip", "kasl.admin_role", "kasl.admin_role_permission",
                            "kasl.admin_menu_super_admin_only", "kasl.spring_session",
                            "kasl.spring_session_attributes", "kasl.maintenance_preview_link",
                            "kasl.maintenance_preview_round", "kasl.form_reply_token", "kasl.rate_limit")),
            RetentionTables.core(
                    "설정, 운영 상태, 메일 발송함, 개인정보 노출 점검의 결과(찾은 값은 두지 않는다), 보내기 전의 업로드 차단 알림. 보류할 글이 아니다",
                    List.of("kasl.setting", "kasl.app_start", "kasl.trash_retention_restart",
                            "kasl.retention_hold_grace", "kasl.shedlock",
                            "kasl.backup_exclusion",
                            "kasl.mail_batch", "kasl.mail_health", "kasl.mail_outbox", "kasl.host_job_missing",
                            "kasl.image_slot_state",
                            "kasl.legal_profile_applied", "kasl.retention_setting_applied", "kasl.ip_access_rule",
                            "kasl.maintenance_schedule",
                            "kasl.policy_document", "kasl.internal_plan_read", "kasl.internal_plan_omission",
                            "kasl.launch_step_deferral", "kasl.accessibility_mark",
                            "kasl.site_holiday", "kasl.site_holiday_check", "kasl.work_hours", "kasl.work_hours_day",
                            "kasl.work_hours_exemption", "kasl.scheduled_publish_failure", "kasl.replay_run",
                            "kasl.redirect", "kasl.popup_zone_item", "kasl.exposure_allow_value",
                            "kasl.exposure_finding", "kasl.exposure_finding_item", "kasl.exposure_scan_cursor",
                            "kasl.file_upload_block_alert")));

    /**
     * 새 버전의 스키마까지 고려한 결과.
     *
     * @param problems
     *            시작을 중단해야 하는 문제
     * @param newerTables
     *            선언이 없지만 새 버전의 스키마 변경이 추가한 것으로 보는 테이블. 경고만 한다
     */
    public record Outcome(List<String> problems, List<String> newerTables) {
    }

    private RetentionTableCheck() {
    }

    /**
     * 코어가 스스로 선언한 코어의 테이블.
     */
    public static List<RetentionTables> coreDeclarations() {
        return CORE;
    }

    /**
     * DB를 읽어 선언과 맞춰 본다.
     *
     * @param jdbcClient
     *            DB
     * @param declared
     *            모듈과 사이트가 등록한 선언({@link RetentionTables} 빈). 코어의 선언은 이 클래스가 더한다
     * @param holdTypes
     *            빈으로 등록한 보류 종류
     * @param contentTypes
     *            콘텐츠 종류(엔티티 테이블은 자동으로 선언된 것으로 본다)
     * @return 문제를 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> findProblems(JdbcClient jdbcClient, List<RetentionTables> declared,
            List<RetentionHoldType> holdTypes, List<ContentType<?>> contentTypes) {
        return findProblems(jdbcClient, declared, holdTypes, contentTypes, Map.of());
    }

    /**
     * DB를 읽어 선언과 맞춰 보고, 회원만 보는 글의 테이블도 맞춰 본다.
     *
     * @param jdbcClient
     *            DB
     * @param declared
     *            모듈과 사이트가 등록한 선언({@link RetentionTables} 빈). 코어의 선언은 이 클래스가 더한다
     * @param holdTypes
     *            빈으로 등록한 보류 종류
     * @param contentTypes
     *            콘텐츠 종류(엔티티 테이블은 자동으로 선언된 것으로 본다)
     * @param membersOnlyTables
     *            회원만 보는 글의 테이블(스키마를 붙인 이름)에서 그것을 적은 종류로. 콘텐츠 종류와 신고 대상의 {@code ContentVisibility.membersOnly(…)}에서 온다
     * @return 문제를 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> findProblems(JdbcClient jdbcClient, List<RetentionTables> declared,
            List<RetentionHoldType> holdTypes, List<ContentType<?>> contentTypes,
            Map<String, String> membersOnlyTables) {
        return compare(RetentionTableCatalog.tables(jdbcClient), declared, holdTypes, contentTypes,
                membersOnlyTables);
    }

    /**
     * {@link RetentionTables#notHeld}로 선언한 사이트의 테이블에 있는 긴 글 열. 개인정보나 사람이 작성한 글이 들어갈 수 있는데 보류와 처리방침에서 모두 빠진다. 오류가 아니라
     * 경고다: 이미 운영하는 사이트가 업그레이드한 뒤 시작하지 못하게 하지 않는다.
     *
     * @param jdbcClient
     *            DB
     * @param declared
     *            모듈과 사이트가 등록한 선언
     * @return 확인할 열을 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> findTextColumnWarnings(JdbcClient jdbcClient, List<RetentionTables> declared) {
        Map<String, List<String>> longTexts = RetentionTableCatalog.longTextColumns(jdbcClient);
        List<String> warnings = new ArrayList<>();
        for (RetentionTables declaration : declared) {
            if (declaration.kind() != RetentionTables.Kind.NOT_HELD) {
                continue;
            }
            for (String table : declaration.tables()) {
                List<String> columns = longTexts.getOrDefault(table, List.of())
                        .stream()
                        .filter(column -> !declaration.textColumns()
                                .containsKey(column))
                        .toList();
                if (!columns.isEmpty()) {
                    warnings.add(
                            "보류 대상이 아니라고 선언한 테이블 " + table + "에 긴 글을 저장할 수 있는 열이 있습니다: " + String.join(", ", columns)
                                    + ". 개인정보나 사람이 작성한 글을 저장하면 RetentionTables.heldBy(…)로 선언하세요. 아니면 "
                                    + "RetentionTables.notHeld(…).withTextColumns(\"<열>: <이유>\")로 열마다 이유를 작성하세요");
                }
            }
        }
        return warnings;
    }

    /**
     * 테이블 목록과 선언을 맞춰 본다(DB 없이).
     *
     * @param actualTables
     *            실제 테이블(스키마를 붙인 이름)
     * @param declared
     *            모듈과 사이트의 선언. 코어의 선언은 이 메소드가 더한다
     * @param holdTypes
     *            빈으로 등록한 보류 종류
     * @param contentTypes
     *            콘텐츠 종류
     * @return 문제를 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> compare(List<String> actualTables, List<RetentionTables> declared,
            List<RetentionHoldType> holdTypes, List<ContentType<?>> contentTypes) {
        return compare(actualTables, declared, holdTypes, contentTypes, Map.of());
    }

    /**
     * 테이블 목록과 선언을 맞춰 보고, 회원만 보는 글의 테이블이 DB에 있고 보관 성격 선언이 있는지 본다(DB 없이). 회원만 보는 글의 테이블 이름이 틀리면 코어가 공개 노출 경로에서 그 글을 막지
     * 못하므로 시작하지 않게 한다.
     *
     * @param actualTables
     *            실제 테이블(스키마를 붙인 이름)
     * @param declared
     *            모듈과 사이트의 선언. 코어의 선언은 이 메소드가 더한다
     * @param holdTypes
     *            빈으로 등록한 보류 종류
     * @param contentTypes
     *            콘텐츠 종류
     * @param membersOnlyTables
     *            회원만 보는 글의 테이블에서 그것을 적은 종류로
     * @return 문제를 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> compare(List<String> actualTables, List<RetentionTables> declared,
            List<RetentionHoldType> holdTypes, List<ContentType<?>> contentTypes,
            Map<String, String> membersOnlyTables) {
        return check(actualTables, declared, holdTypes, contentTypes, membersOnlyTables, Set.of()).problems();
    }

    /**
     * 테이블 목록과 선언을 맞춰 보되, 새 버전의 스키마 변경이 적용된 스키마의 선언 없는 테이블은 문제에서 제외하고 따로 돌려준다(DB 없이).
     *
     * @param newerSchemas
     *            이 앱이 모르는 새 버전의 변경이 적용된 스키마. 같은 버전이면 비어 있다
     * @return 문제와 경고할 테이블
     */
    public static Outcome check(List<String> actualTables, List<RetentionTables> declared,
            List<RetentionHoldType> holdTypes, List<ContentType<?>> contentTypes,
            Map<String, String> membersOnlyTables, Set<String> newerSchemas) {
        List<String> problems = new ArrayList<>();
        Set<String> holdTypeNames = new TreeSet<>();
        for (RetentionHoldType type : holdTypes) {
            holdTypeNames.add(type.type());
        }
        Set<String> contentTypeNames = new TreeSet<>();
        Map<String, List<String>> owners = new LinkedHashMap<>();
        for (ContentType<?> type : contentTypes) {
            contentTypeNames.add(type.type());
            owners.computeIfAbsent(type.table(), key -> new ArrayList<>())
                    .add("콘텐츠 종류 " + type.type() + "의 엔티티 테이블(자동)");
        }
        List<RetentionTables> all = new ArrayList<>(CORE);
        all.addAll(declared);
        for (RetentionTables declaration : all) {
            RetentionHoldType holdType = declaration.holdType();
            if (holdType != null && !holdTypeNames.contains(holdType.type())) {
                problems.add("보류 종류 " + holdType.type() + "가 빈으로 등록되지 않았습니다(선언한 테이블: "
                        + String.join(", ", declaration.tables())
                        + "). RetentionHoldType을 @Bean으로 등록하고 그 빈을 heldBy에 넘기세요");
            }
            String contentType = declaration.contentType();
            if (contentType != null && !contentTypeNames.contains(contentType)) {
                problems.add("콘텐츠 종류 " + contentType + "가 빈으로 등록되지 않았습니다(선언한 테이블: "
                        + String.join(", ", declaration.tables()) + ")");
            }
            for (String table : declaration.tables()) {
                if (declaration.kind() == RetentionTables.Kind.CORE && owners.containsKey(table)) {
                    // 코어의 콘텐츠 종류(팝업존 등)는 등록되면 엔티티 테이블이 자동으로 선언된다. 등록되지 않은 앱을 위해 코어 목록에도 둔다.
                    continue;
                }
                owners.computeIfAbsent(table, key -> new ArrayList<>())
                        .add(declaration.describe());
            }
        }
        for (Map.Entry<String, List<String>> owner : owners.entrySet()) {
            if (owner.getValue()
                    .size() > 1) {
                problems.add("테이블 " + owner.getKey() + "을 두 번 선언했습니다: " + String.join(", ", owner.getValue())
                        + ". 하나만 두세요(콘텐츠 종류의 엔티티 테이블은 자동으로 선언되므로 선언하지 않습니다)");
            }
        }
        Set<String> actual = new TreeSet<>(actualTables);
        List<String> undeclared = new ArrayList<>();
        List<String> newerTables = new ArrayList<>();
        for (String table : actual) {
            if (!owners.containsKey(table)) {
                (newerSchemas.contains(table.substring(0, table.indexOf('.'))) ? newerTables : undeclared).add(table);
            }
        }
        if (!undeclared.isEmpty()) {
            problems.add("보관 성격을 선언하지 않은 테이블이 있습니다: " + String.join(", ", undeclared) + ". " + HOW);
        }
        List<String> missing = owners.keySet()
                .stream()
                .filter(table -> !actual.contains(table))
                .sorted()
                .toList();
        if (!missing.isEmpty()) {
            problems.add("선언했지만 DB에 없는 테이블이 있습니다: " + String.join(", ", missing)
                    + ". 이름이 틀렸거나 그 테이블을 만드는 스키마 변경 파일이 없습니다");
        }
        for (Map.Entry<String, String> membersOnly : membersOnlyTables.entrySet()) {
            String table = membersOnly.getKey();
            if (!actual.contains(table)) {
                problems.add("회원만 보는 글 " + membersOnly.getValue() + "의 테이블 " + table
                        + "이 DB에 없습니다: 이름이 틀리면 코어가 공개 노출 경로에서 그 글을 차단하지 못합니다. "
                        + "ContentVisibility.membersOnly(권한 판단, \"site.<테이블>\", …)에 글을 담은 테이블을 스키마를 붙여 지정하세요");
            } else if (!owners.containsKey(table)) {
                problems.add("회원만 보는 글 " + membersOnly.getValue() + "의 테이블 " + table
                        + "에 보관 성격 선언이 없습니다: 회원 글의 테이블이면 RetentionTables.heldBy(보류 종류, \"" + table
                        + "\")로 선언하세요");
            }
        }
        return new Outcome(List.copyOf(problems), List.copyOf(newerTables));
    }
}
