package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.internal.NewerSchema;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.OrganizationType;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyHoldLinks;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionAccessResponseNotice;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.retention.RestoredHoldGrace;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionNoticeRecipient;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.retention.RetentionSettings;
import dev.isaacwell.kasl.retention.RetentionSiteProfile;
import dev.isaacwell.kasl.retention.RetentionTableCheck;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.retention.internal.AccessLogRequestWriter;
import dev.isaacwell.kasl.retention.internal.AccessResponseNoticeController;
import dev.isaacwell.kasl.retention.internal.CoreHoldSnapshots;
import dev.isaacwell.kasl.retention.internal.CoreHoldTargetSearches;
import dev.isaacwell.kasl.retention.internal.HoldSnapshotRepository;
import dev.isaacwell.kasl.retention.internal.NewerSchemaAlert;
import dev.isaacwell.kasl.retention.internal.RetentionSchedules;
import dev.isaacwell.kasl.retention.internal.RestoredHoldGraceRepository;
import dev.isaacwell.kasl.retention.internal.RetentionHoldController;
import dev.isaacwell.kasl.retention.internal.RetentionHoldNotices;
import dev.isaacwell.kasl.retention.internal.RetentionHoldRepository;
import dev.isaacwell.kasl.retention.internal.RetentionHoldTargets;
import dev.isaacwell.kasl.retention.internal.RetentionPrivacyHoldLinks;
import dev.isaacwell.kasl.retention.internal.RetentionTableCatalog;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.annotation.Order;

/**
 * 자동 삭제 보류의 자동 구성.
 *
 * <p>
 * 보류 서비스는 DB가 있는 모든 모드에서 켜진다(복원 뒤 다시 적용과 서버 명령이 부르는 삭제도 코어의 영구 삭제 확인을 거친다). 관리 API는 웹 서버가 뜨는 앱 모드에서만 켜진다. 만료 알림의 예약 작업은
 * {@link KaslSchedulingAutoConfiguration}이 등록한다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslI18nAutoConfiguration.class,
        KaslMailAutoConfiguration.class, KaslLegalAutoConfiguration.class,
        KaslPrivacyAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, JdbcClient.class})
class KaslRetentionAutoConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(KaslRetentionAutoConfiguration.class);

    /** 기한 삭제 선언의 실행. */
    @Bean
    RetentionSchedules retentionSchedules(ObjectProvider<RetentionSchedule> schedules, RetentionHoldOperations holds,
            AuditLog auditLog, ObjectProvider<Settings> settings, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new RetentionSchedules(schedules.orderedStream()
                .toList(), holds, auditLog, settings.getIfAvailable(), jdbcClient,
                new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    RetentionHoldRepository retentionHoldRepository(JdbcClient jdbcClient) {
        return new RetentionHoldRepository(jdbcClient);
    }

    /** 백업에서 복원한 뒤, 사라진 법적 보류를 다시 등록할 때까지 보류를 묻는 자동 삭제를 멈추는 기간. */
    @Bean
    RestoredHoldGrace restoredHoldGrace(JdbcClient jdbcClient, Clock clock) {
        return new RestoredHoldGrace(new RestoredHoldGraceRepository(jdbcClient), clock);
    }

    /** 마무리: 사라진 법적 보류를 다시 등록할 때까지 보류를 묻는 자동 삭제를 멈춘다. */
    @Bean
    @Order(100)
    ReplayFinisher retentionHoldReplayFinisher(RestoredHoldGrace grace) {
        return grace.replayFinisher();
    }

    /**
     * 자동 삭제 보류. 코어의 영구 삭제 전 확인 장치({@code ContentPurgeGuard})이기도 하다: 보류 중인 글은 휴지통 비우기와 보관 기간 만료에도 남는다.
     */
    @Bean
    RetentionHoldOperations retentionHolds(RetentionHoldRepository repository, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, ObjectProvider<RetentionHoldType> types,
            ObjectProvider<ContentType<?>> contentTypes, AuditLog auditLog, AuditContextProvider contextProvider,
            ObjectProvider<RepeatedOpsAlerts> opsAlerts, ObjectProvider<RetentionSiteProfile> profile,
            ObjectProvider<SiteLegalProfiles> legal, ObjectProvider<FileVault> fileVault,
            ObjectProvider<StoredFiles> files, RestoredHoldGrace grace,
            KaslProperties properties, Clock clock) {
        Path requestFile = properties.retention()
                .accessLogRequestFile();
        AccessLogRequestWriter accessLogRequests = requestFile == null
                ? null
                : new AccessLogRequestWriter(requestFile, clock);
        return new RetentionHoldOperations(repository, new HoldSnapshotRepository(jdbcClient),
                fileVault::getIfAvailable,
                content -> CoreHoldSnapshots.content(jdbcClient, content, files::getIfAvailable),
                new TransactionTemplate(transactionManager),
                () -> types
                        .orderedStream()
                        .toList(),
                () -> contentTypes.orderedStream()
                        .toList(),
                auditLog, contextProvider, opsAlerts.getIfAvailable(), () -> siteProfile(profile, legal),
                accessLogRequests, grace, clock);
    }

    /**
     * 마스터 키를 변경하면 보류 시점 사본의 감싼 데이터 키를 다시 감싼다. 사본의 내용(칸의 암호문, 파일)은 바꾸지 않는다.
     */
    @Bean
    @ConditionalOnBean(ServerKeys.class)
    RekeyTargetProvider holdSnapshotRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        Sealer sealer = FileVault.sealer(keys);
        List<RekeyTarget> targets = List.of(
                SealedColumn.of(sealer, "kasl.rekey.target.hold-snapshot-text")
                        .column("kasl_retained.hold_snapshot", "text_wrapped_key")
                        .contextColumns("text_key_name")
                        .context(row -> String.valueOf(row.get("text_key_name")))
                        .build(jdbcClient, transactionManager),
                SealedColumn.of(sealer, "kasl.rekey.target.hold-snapshot-file")
                        .column("kasl_retained.hold_snapshot_file", "wrapped_key")
                        .contextColumns("vault_name")
                        .context(row -> String.valueOf(row.get("vault_name")))
                        .build(jdbcClient, transactionManager));
        return () -> targets;
    }

    /**
     * 자동 삭제 보류의 종류 이름(회원, 회원 글 등)을 공용 도우미에 알린다. 콘텐츠 종류는 콘텐츠의 이름이 먼저다.
     */
    @Bean
    @Order(200)
    TypeNameSource retentionHoldTypeNames(ObjectProvider<RetentionHoldOperations> holds) {
        return () -> {
            Map<String, String> keys = new LinkedHashMap<>();
            holds.getObject()
                    .types()
                    .forEach(type -> keys.put(type.type(), type.labelKey()));
            return keys;
        };
    }

    /**
     * 보류 대상 본인에게 보내는 통지. 받는 사람은 모듈이 등록한 {@link RetentionNoticeRecipient}가 찾는다(회원 모듈: 회원).
     */
    @Bean
    @ConditionalOnBean({MailComposer.class, MailOutbox.class})
    RetentionHoldNotices retentionHoldNotices(RetentionHoldOperations holds,
            ObjectProvider<RetentionNoticeRecipient> recipients,
            MailComposer composer, MailOutbox outbox, KaslLocales locales, MessageSource messages, AuditLog auditLog) {
        return new RetentionHoldNotices(holds, () -> recipients.orderedStream()
                .toList(), composer, outbox, locales, messages, auditLog);
    }

    /** 열람 요구에 답변할 때 넣는 안내 문구 설정. */
    @Bean
    SettingDefinitions kaslRetentionSettingDefinitions() {
        return RetentionSettings::all;
    }

    /**
     * 처리방침 초안이 쓰는 사실: 열람 요구에 답변할 때 넣는 안내 문구를 어떻게 표시할지와, 운영 주체가 고친 글. 기본 문구를 쓰면 글을 내지 않는다(처리방침에는 처리방침용 문장이 따로 있다). 설정
     * 저장소가 없으면 정하지 않은 것으로 적는다.
     */
    @Bean
    PolicyFactProvider retentionPolicyFacts(ObjectProvider<Settings> settings) {
        return () -> {
            Settings store = settings.getIfAvailable();
            if (store == null) {
                return List.of(PolicyFact.of(PolicyTemplates.RETENTION_ACCESS_RESPONSE_NOTICE,
                        RetentionAccessResponseNotice.UNDECIDED.name()));
            }
            PolicyFact choice = PolicyFact.of(PolicyTemplates.RETENTION_ACCESS_RESPONSE_NOTICE, store.get(
                    RetentionSettings.ACCESS_RESPONSE_NOTICE)
                    .name());
            String custom = store.get(RetentionSettings.ACCESS_RESPONSE_NOTICE_TEXT);
            return custom.isBlank()
                    ? List.of(choice)
                    : List.of(choice, PolicyFact.of(PolicyTemplates.RETENTION_ACCESS_RESPONSE_NOTICE_TEXT, custom));
        };
    }

    /**
     * 정보주체 요구, 유출 사고, 제공 대장을 파기하기 전에 보류가 있는지 확인하는 빈. 기록과 이어진 보류가 살아 있거나 기록 자체에 보류가 걸렸으면 파기하지 않는다.
     */
    @Bean
    PrivacyHoldLinks retentionPrivacyHoldLinks(RetentionHoldOperations holds) {
        return new RetentionPrivacyHoldLinks(holds);
    }

    /** 정보주체 요구를 보류 대상으로 등록한다: 자동 파기가 보류 중인 요구를 건너뛴다. 이름·연락처로 찾는다. */
    @Bean
    RetentionHoldType privacyRequestRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(PrivacyFeature.REQUEST_TYPE, "kasl.retention.type.privacy-request",
                HoldTargetReauth.NOT_REQUIRED,
                CoreHoldTargetSearches.privacyRequests(jdbcClient), CoreHoldSnapshots.privacyRequests(jdbcClient));
    }

    /** 유출 사고를 보류 대상으로 등록한다. 제목으로 찾는다. */
    @Bean
    RetentionHoldType privacyIncidentRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(PrivacyFeature.INCIDENT_TYPE, "kasl.retention.type.privacy-incident",
                HoldTargetReauth.REQUIRED,
                CoreHoldTargetSearches.privacyIncidents(jdbcClient), CoreHoldSnapshots.privacyIncidents(jdbcClient));
    }

    /** 제공 대장의 행을 보류 대상으로 등록한다. 받는 곳·목적으로 찾는다. */
    @Bean
    RetentionHoldType privacyProvisionRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(PrivacyFeature.PROVISION_TYPE, "kasl.retention.type.privacy-provision",
                HoldTargetReauth.REQUIRED,
                CoreHoldTargetSearches.privacyProvisions(jdbcClient), CoreHoldSnapshots.privacyProvisions(jdbcClient));
    }

    /** 폼 제출을 보류 대상으로 등록한다: 야간 파기가 보류 중인 제출을 건너뛴다. 입력한 값으로 찾는다. */
    @Bean
    RetentionHoldType formSubmissionRetentionHoldType(JdbcClient jdbcClient) {
        return RetentionHoldType.of(FormSubmissionService.TARGET, "kasl.retention.type.form-submission",
                HoldTargetReauth.NOT_REQUIRED,
                CoreHoldTargetSearches.formSubmissions(jdbcClient), CoreHoldSnapshots.formSubmissions(jdbcClient));
    }

    /**
     * 보류 화면의 운영 주체. 사이트가 {@link RetentionSiteProfile} 빈을 두면 그것, 없으면 운영 주체의 법적 성격(설정 파일 {@code kasl.legal})의 질문 1을 따른다.
     * 둘 다 없으면 {@code UNKNOWN}이다.
     */
    static RetentionSiteProfile siteProfile(ObjectProvider<RetentionSiteProfile> profile,
            ObjectProvider<SiteLegalProfiles> legal) {
        RetentionSiteProfile site = profile.getIfAvailable();
        if (site != null) {
            return site;
        }
        SiteLegalProfiles profiles = legal.getIfAvailable();
        if (profiles == null) {
            return RetentionSiteProfile.unknown();
        }
        RetentionSiteProfile.OperatorKind kind = operatorKind(profiles.current()
                .organizationType());
        return () -> kind;
    }

    /** 운영 주체의 종류(운영 주체의 법적 성격 질문 1)를 보류 화면의 운영 주체로 바꾼다. */
    static RetentionSiteProfile.OperatorKind operatorKind(OrganizationType type) {
        return switch (type) {
            case NONPROFIT -> RetentionSiteProfile.OperatorKind.NON_PROFIT;
            case COMMERCIAL -> RetentionSiteProfile.OperatorKind.COMMERCIAL;
        };
    }

    /**
     * 점검 알림: 운영 주체의 법적 성격이 영리가 아닌데 형사소송법 제215조의2의 보전요청(근거 "법령상 보존 의무")으로 건 보류가 살아 있다. 지금 상태에서 셈한다.
     */
    @Bean
    ReviewAlertProvider retentionPreservationAlertProvider(RetentionHoldOperations holds) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            int count = holds.statutoryHoldsOnNonCommercialSite();
            if (count == 0) {
                return List.of();
            }
            // 글의 값: 건수
            return List.of(new ReviewAlert(CoreReviewAlertType.RETENTION_PRESERVATION_NOT_COMMERCIAL, "open", count,
                    null, List.of(count)));
        });
    }

    /** 점검 알림: 끝난 보류 가운데 본인에게 알릴 것으로 정했는데 통지 기록이 없는 것. */
    @Bean
    ReviewAlertProvider retentionNoticeAfterEndAlertProvider(RetentionHoldOperations holds) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            int count = holds.noticeMissingAfterEnd();
            return count == 0
                    ? List.of()
                    : List.of(ReviewAlert.counted(CoreReviewAlertType.RETENTION_NOTICE_AFTER_END, "missing", count));
        });
    }

    /** 점검 알림: 살아 있는 보류 가운데 지금 본인에게 알릴 수 있는데 통지 기록이 없는 것. */
    @Bean
    ReviewAlertProvider retentionNoticeMissingAlertProvider(RetentionHoldOperations holds) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            int count = holds.noticeMissingActive();
            return count == 0
                    ? List.of()
                    : List.of(ReviewAlert.counted(CoreReviewAlertType.RETENTION_NOTICE_MISSING, "missing", count));
        });
    }

    /** 점검 알림: 백업에서 복원한 뒤 사라진 보류를 다시 등록할 마지막 날. 자동 삭제를 쉬는 동안 보인다. */
    @Bean
    ReviewAlertProvider retentionHoldRestoredAlertProvider(RetentionHoldOperations holds) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            LocalDate until = holds.restoredUntil();
            return until == null
                    ? List.of()
                    : List.of(new ReviewAlert(CoreReviewAlertType.RETENTION_HOLD_RESTORED, "restored", null, until,
                            List.of()));
        });
    }

    /** 점검 알림: 만료가 다가온 자동 삭제 보류. */
    @Bean
    ReviewAlertProvider retentionHoldAlertProvider(RetentionHoldOperations holds) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            RetentionHoldOperations.ExpiringSoon soon = holds.expiringSoon();
            LocalDate earliest = soon.earliest();
            if (soon.count() == 0 || earliest == null) {
                return List.of();
            }
            // 글의 값: 건수, 가장 이른 만료일
            return List.of(new ReviewAlert(CoreReviewAlertType.RETENTION_HOLD_EXPIRING, "expiring", soon.count(),
                    earliest, List.of(soon.count(), earliest)));
        });
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 관리 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        RetentionHoldTargets retentionHoldTargets(RetentionHoldOperations holds,
                ObjectProvider<ContentType<?>> contentTypes,
                JdbcClient jdbcClient) {
            return new RetentionHoldTargets(holds, () -> contentTypes.orderedStream()
                    .toList(), jdbcClient);
        }

        /** 종류의 이름이 겹치지 않는지, 종류마다의 대상 찾기가 실제 DB에서 도는지 시작할 때 본다. 열의 이름이 틀리면 화면에서 열이 조용히 빠지므로 시작하지 않는다. */
        @Bean
        SmartInitializingSingleton retentionHoldTargetSearchCheck(RetentionHoldTargets targets,
                ObjectProvider<RetentionHoldType> types) {
            return () -> {
                RetentionHoldTargets.requireDistinctTypes(types.orderedStream()
                        .toList());
                targets.verifySearches();
            };
        }

        @Bean
        RetentionHoldController retentionHoldController(RetentionHoldOperations holds,
                ObjectProvider<RetentionHoldNotices> notices, MessageSource messages, PrivacyRequests requests,
                ProvisionLedger ledger, RetentionHoldTargets targets) {
            return new RetentionHoldController(holds, notices.getIfAvailable(), messages, requests, ledger, targets);
        }

        /** 열람 요구에 답변할 때 넣는 안내 문구 API. 설정 저장소가 없는 구성에서는 404다. */
        @Bean
        AccessResponseNoticeController accessResponseNoticeController(MessageSource messages,
                ObjectProvider<Settings> settings, PlatformTransactionManager transactionManager) {
            return new AccessResponseNoticeController(messages, settings.getIfAvailable(),
                    new TransactionTemplate(transactionManager));
        }

        /**
         * 실제 DB의 테이블과 테이블의 보관 성격 선언({@link RetentionTables})을 맞춰 보고, 선언 없는 테이블이 있으면 시작하지 않는다. DB의 스키마가 이 앱보다 새
         * 버전이면({@link NewerSchema}) 새 버전이 추가한 테이블은 로그와 운영 알림으로 알리고 시작한다: 시작하지 않으면 되돌리기와 배포 중의 재부팅에서 사이트가 중단된다. 끄는 설정
         * {@code kasl.retention.table-check=false}는 개발 환경에서만 받는다: {@code kasl-test}가 여러 테스트 앱이 한 DB를 함께 쓰는 모듈의 테스트에서
         * 끄고, 사이트는 시작 계약 테스트({@code SiteStartupTest})가 같은 검사를 따로 돈다.
         */
        @Bean
        SmartInitializingSingleton retentionTableCheck(JdbcClient jdbcClient,
                ObjectProvider<RetentionTables> declarations, ObjectProvider<RetentionHoldType> holdTypes,
                ObjectProvider<ContentType<?>> contentTypes, ObjectProvider<MembersOnlyTables> membersOnly,
                ObjectProvider<TradeRecordSource> tradeRecords, ObjectProvider<RepeatedOpsAlerts> alerts,
                ObjectProvider<Clock> clock, KaslProperties properties) {
            return () -> {
                if (!properties.retention()
                        .tableCheck()) {
                    if (properties.environment() == KaslEnvironment.PRODUCTION) {
                        throw new IllegalStateException(
                                "kasl.retention.table-check=false는 개발 환경에서만 사용할 수 있습니다: 운영에서는 테이블의 보관 성격 선언을 언제나 검사합니다");
                    }
                    return;
                }
                List<RetentionTables> declared = Stream.concat(declarations.orderedStream(),
                        tradeRecords.orderedStream()
                                .map(TradeRecordSource::retentionTables))
                        .toList();
                List<NewerSchema.Stage> newer = NewerSchema.find(jdbcClient, KaslMigrator.discoverModules());
                RetentionTableCheck.Outcome outcome = RetentionTableCheck.check(
                        RetentionTableCatalog.tables(jdbcClient), declared,
                        holdTypes.orderedStream()
                                .toList(),
                        contentTypes.orderedStream()
                                .toList(),
                        membersOnlyTables(membersOnly), newer.stream()
                                .flatMap(stage -> stage.schemas()
                                        .stream())
                                .collect(Collectors.toSet()));
                List<String> problems = outcome.problems();
                if (!problems.isEmpty()) {
                    throw new IllegalStateException("테이블의 보관 성격 선언이 DB와 맞지 않습니다:\n  " + String.join("\n  ",
                            problems));
                }
                if (!outcome.newerTables()
                        .isEmpty()) {
                    new NewerSchemaAlert(alerts.getIfAvailable(), clock.getIfAvailable(Clock::systemUTC))
                            .send(outcome.newerTables(), newer);
                }
                RetentionTableCheck.findTextColumnWarnings(jdbcClient, declared)
                        .forEach(LOG::warn);
            };
        }

        /**
         * 기한 삭제 선언({@link RetentionSchedule})이 DB와 맞는지 확인하고, 맞지 않으면 시작하지 않는다. 선언이 없는 사이트에서는 아무것도 하지 않는다.
         */
        @Bean
        SmartInitializingSingleton retentionScheduleCheck(RetentionSchedules schedules,
                ObjectProvider<RetentionTables> declarations, MessageSource messages) {
            return () -> {
                List<String> problems = schedules.findProblems(declarations.orderedStream()
                        .toList(), messages);
                if (!problems.isEmpty()) {
                    throw new IllegalStateException("기한 삭제 선언(RetentionSchedule)이 맞지 않습니다:\n  "
                            + String.join("\n  ", problems));
                }
            };
        }

        private static Map<String, String> membersOnlyTables(ObjectProvider<MembersOnlyTables> membersOnly) {
            MembersOnlyTables tables = membersOnly.getIfAvailable();
            return tables == null ? Map.of() : tables.tables();
        }
    }
}
