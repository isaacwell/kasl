package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.security.internal.SecurityAuditAction;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.internal.AdminRecoveryCodes;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.exposure.internal.ExposureService;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.internal.HoldSnapshotRepository;
import dev.isaacwell.kasl.security.internal.MasterKeyRekeying;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * 마스터 키를 변경한 뒤의 코어 자료: 앱은 새 키로 뜨고 예전 키는 {@code previous-master-keys}에 있다. 예전 키로 잠근 값이 그대로 열리고, 매시 작업이 새 키로 옮기며, 지워도 되는
 * 때를 운영 알림으로 알린다. 신고·댓글의 자료는 각 모듈의 테스트가 본다.
 *
 * <p>
 * 키로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.security.master-key=" + MasterKeyRotationTest.NEW,
        "kasl.security.previous-master-keys.20261224=" + MasterKeyRotationTest.OLD,
        "kasl.ops-alert.recipients=" + MasterKeyRotationTest.OPS_EMAIL})
class MasterKeyRotationTest {

    static final String OLD = "test-old-master-key-not-a-real-secret-0001";

    static final String NEW = "test-new-master-key-not-a-real-secret-0002";

    private static final String UNKNOWN = "test-unknown-master-key-not-a-real-secret-0003";

    static final String OPS_EMAIL = "ops-0177@example.com";

    private static final byte[] DOCUMENT = "요청서 본문".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MasterKeyRekeying rekeying;

    @Autowired
    private ServerKeys serverKeys;

    @Autowired
    private FileVault vault;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private RepeatedOpsAlerts alerts;

    @Autowired
    private MessageSource messages;

    @Autowired
    private List<RekeyTargetProvider> providers;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminRecoveryCodes recoveryCodes;

    @Autowired
    private ExposureService exposures;

    private final Logger rekeyingLogger = (Logger) LoggerFactory.getLogger(MasterKeyRekeying.class);

    private final ListAppender<ILoggingEvent> logEvents = new ListAppender<>();

    /** 콘솔 출력은 같은 JVM의 다른 테스트가 바꾼 로그 설정에 따라 잡히지 않을 수 있어, 로거에 직접 붙어서 본다. */
    @BeforeEach
    void captureLog() {
        logEvents.start();
        rekeyingLogger.setLevel(Level.INFO);
        rekeyingLogger.addAppender(logEvents);
    }

    @AfterEach
    void releaseLog() {
        rekeyingLogger.detachAppender(logEvents);
        rekeyingLogger.setLevel(null);
        logEvents.stop();
    }

    /** 다시 암호화가 남긴 로그 전체. 예외가 붙은 로그는 예외의 글까지 넣는다. */
    private String logged() {
        return logEvents.list.stream()
                .map(event -> event.getFormattedMessage() + "\n" + ThrowableProxyUtil.asString(event
                        .getThrowableProxy()))
                .collect(Collectors.joining("\n"));
    }

    @BeforeEach
    void cleanUp() {
        LogLeakMarkers.register(OLD, NEW, UNKNOWN);
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 지금 키로 잠긴 열을 다른 키로 잠근 것으로 되돌린다: "키를 변경하기 전에 저장한 자료"를 만든다. */
    private static int sealWith(String master, String purpose, String table, String column,
            Function<Map<String, Object>, String> context,
            String... contextColumns) {
        return SealedColumn
                .of(new Sealer(new ServerKeys(master, List.of(NEW)), purpose, table + "." + column), "kasl.test")
                .column(table, column)
                .contextColumns(contextColumns)
                .context(context)
                .build(db(), new DataSourceTransactionManager(KaslPostgres.shared()
                        .database()
                        .superuserDataSource()))
                .rekey(100)
                .resealed();
    }

    private static int sealVaultWith(String master) {
        return sealWith(master, FileVault.SEAL_PURPOSE, "kasl.file_vault", "wrapped_key",
                row -> String.valueOf(row.get("vault_name")),
                "vault_name");
    }

    private long createDocument() {
        return vault.storeDocument(Owner.of("legal-request", 12), "요청서.pdf", "application/pdf", DOCUMENT)
                .id();
    }

    /** 비공개 항목이 든 사본 하나. 돌려주는 값은 사본의 id다. */
    private long createSnapshot() {
        long hold = db()
                .sql("""
                        INSERT INTO kasl.retention_hold (target_type, target_id, reason, expires_on, created_by_name, created_at,
                                                         updated_at)
                        VALUES ('test-article', 1, '시험', current_date + 30, '김시험', now(), now())
                        RETURNING id
                        """)
                .query(Long.class)
                .single();
        return new HoldSnapshotRepository(jdbcClient).insert(hold, "test-article", 1, RetainedSnapshot.Via.DIRECT,
                null, null, List.of(RetainedField.secret("kasl.retention.field.title", "신고인 연락처")), vault.sealTexts(
                        List.of("신고인 연락처")),
                clock.instant())
                .orElseThrow();
    }

    private List<String> openSnapshot(long id) {
        HoldSnapshotRepository.StoredFields fields = new HoldSnapshotRepository(jdbcClient).fields(id);
        return vault.openTexts(String.valueOf(fields.keyName()), String.valueOf(fields.wrappedKey()), fields.fields()
                .stream()
                .map(HoldSnapshotRepository.StoredField::stored)
                .toList())
                .orElse(List.of());
    }

    private static List<String> keyIds() {
        return db().sql("""
                SELECT DISTINCT substr(sealed, 4, 8) FROM (
                    SELECT wrapped_key AS sealed FROM kasl.file_vault
                    UNION ALL SELECT text_wrapped_key FROM kasl_retained.hold_snapshot
                    UNION ALL SELECT wrapped_key FROM kasl_retained.hold_snapshot_file) all_values
                 WHERE sealed IS NOT NULL
                """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static long auditCount(String action) {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private List<String> opsMails(String subject) {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains(subject))
                .map(mail -> String.valueOf(mail.text()))
                .toList();
    }

    /** 설정에 예전 키가 없는 앱의 시작 검사. 자료와 대상은 이 앱의 것이다. */
    private MasterKeyRekeying createRekeyingWithoutPrevious(String... lost) {
        return new MasterKeyRekeying(new ServerKeys(NEW), Map.of(), List.of(lost), () -> providers.stream()
                .flatMap(provider -> provider.rekeyTargets()
                        .stream())
                .toList(), auditLog, () -> alerts, messages, clock);
    }

    @Nested
    @DisplayName("rekey 테스트")
    class RekeyTest {

        @Test
        @DisplayName("예전 키로 보관한 서류와 사본의 비공개 항목이 열리고, 작업 뒤에는 새 키만으로 열린다")
        void rekey_oldValues_openBeforeAndAfter() {
            // Given
            long document = createDocument();
            long snapshot = createSnapshot();
            int moved = sealVaultWith(OLD)
                    + sealWith(OLD, FileVault.SEAL_PURPOSE, "kasl_retained.hold_snapshot", "text_wrapped_key",
                            row -> String.valueOf(row.get("text_key_name")), "text_key_name");
            List<String> before = keyIds();
            boolean opensBefore = Arrays.equals(vault.open(document, Map.of())
                    .content(), DOCUMENT)
                    && openSnapshot(snapshot).equals(List.of("신고인 연락처"));

            // When
            rekeying.rekey();

            // Then
            assertThat(moved + " " + before + " " + opensBefore).isEqualTo("2 [" + ServerKeys.keyIdOf(OLD) + "] true");
            assertThat(keyIds()).containsExactly(ServerKeys.keyIdOf(NEW));
            assertThat(vault.open(document, Map.of())
                    .content()).isEqualTo(DOCUMENT);
            assertThat(openSnapshot(snapshot)).containsExactly("신고인 연락처");
            // 예전 키 없이 다시 떠도 시작한다: 남은 값이 없다
            createRekeyingWithoutPrevious().checkAtStart(true);
        }

        @Test
        @DisplayName("변경하기 전에 발급한 복구 코드가 옮기기 전에도 뒤에도 맞고, 다른 계정에서는 맞지 않는다")
        void rekey_recoveryCodes_matchBeforeAndAfter() {
            // Given
            long owner = admins.createSuperAdmin()
                    .id();
            long other = admins.createSuperAdmin()
                    .id();
            String code = recoveryCodes.regenerate(owner)
                    .getLast();
            int moved = sealWith(OLD, AdminRecoveryCodes.SEAL_PURPOSE, "kasl.admin_recovery_code", "code_sealed",
                    row -> AdminRecoveryCodes.context(row.get("admin_user_id"), row.get("batch_id")),
                    "admin_user_id", "batch_id");
            boolean matchedBefore = recoveryCodes.match(owner, code)
                    .isPresent();

            // When
            rekeying.rekey();

            // Then
            assertThat(moved).isEqualTo(20);
            assertThat(List.of(matchedBefore, recoveryCodes.match(owner, code)
                    .isPresent(),
                    recoveryCodes.match(other, code)
                            .isPresent()))
                    .containsExactly(true, true, false);
            assertThat(db().sql(
                    "SELECT count(*) FROM kasl.admin_recovery_code WHERE code_sealed LIKE :prefix")
                    .param("prefix", Sealer.prefix(ServerKeys.keyIdOf(NEW)) + "%")
                    .query(Integer.class)
                    .single()).isEqualTo(20);
        }

        @Test
        @DisplayName("변경하기 전에 더한 허용 값이 옮기기 전에도 뒤에도 이미 있는 값이다")
        void rekey_allowedValue_staysKnown() {
            // Given
            AdminPrincipal admin = new AdminPrincipal(1, "root", "최고관리자", 1, "최고관리자", true, Set.of(), null);
            exposures.addAllowedValue(admin, "110-482-937164", "후원 계좌");
            int moved = sealWith(OLD, ExposureService.ALLOW_SEAL_PURPOSE, "kasl.exposure_allow_value", "value_sealed",
                    row -> ExposureService.ALLOW_SEAL_CONTEXT);
            Throwable before = catchThrowable(() -> exposures.addAllowedValue(admin, "110482937164", "같은 값"));

            // When
            rekeying.rekey();

            // Then
            assertThat(moved).isEqualTo(1);
            assertThat(before).isInstanceOf(InvalidInputException.class);
            assertThatThrownBy(() -> exposures.addAllowedValue(admin, "110482937164", "같은 값")).isInstanceOf(
                    InvalidInputException.class);
            // 예전 키 없이 다시 떠도 시작한다: 남은 값이 없다
            createRekeyingWithoutPrevious().checkAtStart(true);
        }

        @Test
        @DisplayName("다시 잠그면 감사 기록에 지문과 건수만 남고, 옮길 것이 없으면 남기지 않는다")
        void rekey_audit_hasKeyIdsAndCountsOnly() {
            // Given
            createDocument();
            sealVaultWith(OLD);

            // When
            rekeying.rekey();
            rekeying.rekey();

            // Then
            String detail = db().sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", SecurityAuditAction.MASTER_KEY_REKEY.code())
                    .query(String.class)
                    .single();
            assertThat(detail).contains(ServerKeys.keyIdOf(OLD), ServerKeys.keyIdOf(NEW), "\"암호화 보관 서류\": 1")
                    .doesNotContain("k2.");
        }

        @Test
        @DisplayName("예전 키의 값이 남아 있지 않으면 지워도 된다고 처음 한 번, 그 뒤 7일마다 알린다. 메일에 키는 나오지 않는다")
        void rekey_nothingLeft_alertsRemovableEverySevenDays() {
            // Given
            createDocument();
            sealVaultWith(OLD);
            String subject = "예전 마스터 키를 삭제해도 됩니다";

            // When
            rekeying.rekey();
            int first = opsMails(subject).size();
            clock.advance(Duration.ofDays(6));
            rekeying.rekey();
            int within = opsMails(subject).size();
            clock.advance(Duration.ofDays(1));
            rekeying.rekey();

            // Then
            List<String> sent = opsMails(subject);
            assertThat(first + " " + within + " " + sent.size()).isEqualTo("1 1 2");
            assertThat(sent.getFirst()).contains(ServerKeys.keyIdOf(OLD) + "(20261224)")
                    .doesNotContain(OLD, NEW);
            assertThat(logged()).contains("지금 키로 다시 암호화했습니다")
                    .doesNotContain(OLD, NEW);
        }

        @Test
        @DisplayName("지난번에 알리지 않은 지문을 지워도 되게 됐으면 7일을 기다리지 않고 알린다(연달아 변경한 때)")
        void rekey_anotherKeyRemovable_alertsAtOnce() {
            // Given
            rekeying.rekey();
            MasterKeyRekeying again = new MasterKeyRekeying(new ServerKeys(UNKNOWN, List.of(NEW, OLD)), Map.of(), List
                    .of(), List::of, auditLog, () -> alerts, messages, clock);

            // When
            again.rekey();

            // Then
            assertThat(opsMails("예전 마스터 키를 삭제해도 됩니다")).hasSize(2)
                    .last()
                    .asString()
                    .contains(ServerKeys.keyIdOf(NEW));
        }

        @Test
        @DisplayName("예전 키가 있는데도 열리지 않는 값이 있으면 지워도 된다고 알리지 않고 건수와 종류를 알린다. 잃어버린 키로 적으면 그 알림도 멈춘다")
        void rekey_brokenValue_alertsUnopenable() {
            // Given
            createDocument();
            sealVaultWith(OLD);
            createDocument();
            db().sql(
                    "UPDATE kasl.file_vault SET wrapped_key = :broken WHERE id = (SELECT max(id) FROM kasl.file_vault)")
                    .param("broken",
                            FileVault.sealer(new ServerKeys(OLD)).seal("kasl.file_vault.wrapped_key", "other.kv", "값"))
                    .update();

            // When
            rekeying.rekey();
            rekeying.rekey();
            clock.advance(Duration.ofDays(8));
            new MasterKeyRekeying(serverKeys, Map.of(), List.of(ServerKeys.keyIdOf(OLD)), () -> providers.stream()
                    .flatMap(provider -> provider.rekeyTargets()
                            .stream())
                    .toList(), auditLog, () -> alerts, messages, clock).rekey();

            // Then
            assertThat(opsMails("마스터 키로 열리지 않는 값이 있습니다")).singleElement()
                    .asString()
                    .contains("암호화 보관 서류 1건", ServerKeys.keyIdOf(OLD));
            assertThat(opsMails("예전 마스터 키를 삭제해도 됩니다")).isEmpty();
            assertThat(auditCount(SecurityAuditAction.MASTER_KEY_REKEY.code())).isEqualTo(1);
        }

        @Test
        @DisplayName("한 대상이 실패해도 나머지 대상은 옮긴다")
        void rekey_oneTargetFails_movesOthers() {
            // Given
            createDocument();
            sealVaultWith(OLD);
            RekeyTarget failing = new RekeyTarget() {

                @Override
                public String purpose() {
                    return "kasl.test.failing";
                }

                @Override
                public String column() {
                    return "kasl.test.failing";
                }

                @Override
                public String nameKey() {
                    return "kasl.test.failing";
                }

                @Override
                public Map<String, Long> countByKeyId() {
                    return Map.of(ServerKeys.keyIdOf(OLD), 1L);
                }

                @Override
                public RekeyResult rekey(int maxRows) {
                    throw new IllegalStateException("테스트가 이 대상을 실패하게 했습니다");
                }
            };
            MasterKeyRekeying withFailing = new MasterKeyRekeying(serverKeys, Map.of(), List.of(), () -> Stream.concat(
                    Stream.of(failing), providers.stream()
                            .flatMap(provider -> provider.rekeyTargets()
                                    .stream()))
                    .toList(), auditLog, () -> alerts, messages, clock);

            // When
            withFailing.rekey();

            // Then
            assertThat(keyIds()).containsExactly(ServerKeys.keyIdOf(NEW));
            assertThat(opsMails("예전 마스터 키를 삭제해도 됩니다")).isEmpty();
        }
    }

    @Nested
    @DisplayName("checkAtStart 테스트")
    class CheckAtStartTest {

        @Test
        @DisplayName("설정에 없는 키로 잠근 값이 있으면 운영에서 시작을 막고, 지문·건수·지금 설정된 지문을 알리며 키는 알리지 않는다")
        void checkAtStart_missingKeyInProduction_throws() {
            // Given
            createDocument();
            createDocument();
            sealVaultWith(OLD);

            // When & Then
            assertThatThrownBy(() -> createRekeyingWithoutPrevious().checkAtStart(true)).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("지문 " + ServerKeys.keyIdOf(OLD))
                    .hasMessageContaining("암호화 보관 서류 2건")
                    .hasMessageContaining("지금 " + ServerKeys.keyIdOf(NEW))
                    .hasMessageContaining("kasl.security.previous-master-keys.<라벨>")
                    .hasMessageNotContaining(OLD)
                    .hasMessageNotContaining(NEW);
        }

        @Test
        @DisplayName("예전 키 자리에 다른 값을 넣으면 시작을 막고, 설정된 키의 지문을 함께 알려 잘못 넣은 것을 알아보게 한다")
        void checkAtStart_wrongPreviousKey_throwsWithConfiguredKeyIds() {
            // Given
            createDocument();
            sealVaultWith(OLD);
            MasterKeyRekeying wrong = new MasterKeyRekeying(new ServerKeys(NEW, List.of(UNKNOWN)), Map.of(ServerKeys
                    .keyIdOf(UNKNOWN), "20261224"), List.of(),
                    () -> providers.stream()
                            .flatMap(provider -> provider.rekeyTargets()
                                    .stream())
                            .toList(),
                    auditLog, () -> alerts, messages, clock);

            // When & Then
            assertThatThrownBy(() -> wrong.checkAtStart(true)).hasMessageContaining("지문 " + ServerKeys.keyIdOf(OLD))
                    .hasMessageContaining("예전 [" + ServerKeys.keyIdOf(UNKNOWN) + "(20261224)]");
        }

        @Test
        @DisplayName("개발 환경에서는 막지 않고 경고만 남긴다(복원을 확인하는 앱이 뜬다)")
        void checkAtStart_missingKeyInDevelopment_warns() {
            // Given
            createDocument();
            sealVaultWith(OLD);

            // When
            createRekeyingWithoutPrevious().checkAtStart(false);

            // Then
            assertThat(logged()).contains("지문 " + ServerKeys.keyIdOf(OLD) + "의 예전 마스터 키로 암호화한 값이 남아 있습니다")
                    .doesNotContain(OLD, NEW);
        }

        @Test
        @DisplayName("잃어버린 키로 적으면 시작하고, 시작할 때마다 감사 기록이 남으며 값은 그대로다")
        void checkAtStart_lostKey_startsAndAudits() {
            // Given
            createDocument();
            sealVaultWith(OLD);
            MasterKeyRekeying lost = createRekeyingWithoutPrevious(ServerKeys.keyIdOf(OLD));

            // When
            lost.checkAtStart(true);
            lost.checkAtStart(true);

            // Then
            assertThat(auditCount(SecurityAuditAction.MASTER_KEY_LOST.code())).isEqualTo(2);
            assertThat(keyIds()).containsExactly(ServerKeys.keyIdOf(OLD));
        }

        @Test
        @DisplayName("예전 키가 설정에 있으면 남은 건수를, 다 옮겼으면 지워도 된다고 시작 로그에 남긴다")
        void checkAtStart_previousKeyConfigured_logsRemaining() {
            // Given
            createDocument();
            sealVaultWith(OLD);

            // When
            rekeying.checkAtStart(true);
            rekeying.rekey();
            rekeying.checkAtStart(true);

            // Then
            assertThat(logged()).contains("마스터 키: 지금 " + ServerKeys.keyIdOf(NEW) + ", 예전 [" + ServerKeys
                    .keyIdOf(OLD) + "(20261224): 남은 값 1건]", "(20261224): 남은 값 없음, 삭제해도 됩니다]");
        }
    }

    @Nested
    @DisplayName("requireRegisteredColumns 테스트")
    class RequireRegisteredColumnsTest {

        private static final String PURPOSE = "example.applicant.contact";

        private MasterKeyRekeying createRekeying(ServerKeys keys, RekeyTarget... targets) {
            return new MasterKeyRekeying(keys, Map.of(), List.of(), () -> List.of(targets), auditLog, () -> alerts,
                    messages, clock);
        }

        private RekeyTarget createTarget(Sealer sealer, String column) {
            return SealedColumn.of(sealer, "kasl.test")
                    .column("site.applicant", column)
                    .context(row -> "applicant:" + row.get("id"))
                    .build(db(), new DataSourceTransactionManager(KaslPostgres.shared()
                            .database()
                            .superuserDataSource()));
        }

        @Test
        @DisplayName("한 용도로 잠근 두 열 가운데 하나만 등록하면 등록하지 않은 열을 알리고 거부한다")
        void requireRegisteredColumns_oneOfTwoColumnsMissing_throws() {
            // Given
            ServerKeys keys = new ServerKeys(NEW);
            Sealer sealer = new Sealer(keys, PURPOSE, "site.applicant.email", "site.applicant.phone");
            MasterKeyRekeying partly = createRekeying(keys, createTarget(sealer, "email"));

            // When & Then
            assertThatThrownBy(partly::requireRegisteredColumns).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("[site.applicant.phone(용도 " + PURPOSE + ")]")
                    .hasMessageContaining("RekeyTargetProvider");
        }

        @Test
        @DisplayName("열은 맞지만 다른 용도의 Sealer로 등록하면 거부한다: 그 대상은 값을 풀지 못한다")
        void requireRegisteredColumns_otherPurpose_throws() {
            // Given
            ServerKeys keys = new ServerKeys(NEW);
            new Sealer(keys, PURPOSE, "site.applicant.email");
            Sealer other = new Sealer(new ServerKeys(NEW), "example.other", "site.applicant.email");
            MasterKeyRekeying mismatched = createRekeying(keys, createTarget(other, "email"));

            // When & Then
            assertThatThrownBy(mismatched::requireRegisteredColumns).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("site.applicant.email(용도 " + PURPOSE + ")");
        }

        @Test
        @DisplayName("열이 모두 등록돼 있으면 지나간다")
        void requireRegisteredColumns_allRegistered_passes() {
            // Given
            ServerKeys keys = new ServerKeys(NEW);
            Sealer sealer = new Sealer(keys, PURPOSE, "site.applicant.email", "site.applicant.phone");
            MasterKeyRekeying complete = createRekeying(keys, createTarget(sealer, "email"), createTarget(sealer,
                    "phone"));

            // When & Then
            assertThatCode(complete::requireRegisteredColumns).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("등록하지 않은 열이 있는 채로 다시 잠그면 예전 키의 값이 없어도 지워도 된다고 알리지 않는다")
        void rekey_unregisteredColumn_doesNotAlertRemovable() {
            // Given
            ServerKeys keys = new ServerKeys(NEW, List.of(OLD));
            Sealer sealer = new Sealer(keys, PURPOSE, "site.applicant.email", "site.applicant.phone");
            RekeyTarget email = new RekeyTarget() {
                @Override
                public String purpose() {
                    return sealer.purpose();
                }

                @Override
                public String column() {
                    return "site.applicant.email";
                }

                @Override
                public String nameKey() {
                    return "kasl.test";
                }

                @Override
                public Map<String, Long> countByKeyId() {
                    return Map.of();
                }

                @Override
                public RekeyResult rekey(int maxRows) {
                    return new RekeyResult(0, 0);
                }
            };

            // When
            createRekeying(keys, email).rekey();

            // Then
            assertThat(opsMails("예전 마스터 키를 삭제해도 됩니다")).isEmpty();
        }
    }
}
