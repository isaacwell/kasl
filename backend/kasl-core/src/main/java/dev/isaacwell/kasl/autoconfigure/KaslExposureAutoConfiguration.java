package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.exposure.ExposureAuthorNotifier;
import dev.isaacwell.kasl.exposure.ExposureFeature;
import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.exposure.internal.ExposureReviewAlertType;
import dev.isaacwell.kasl.exposure.internal.ExposureService;
import dev.isaacwell.kasl.exposure.internal.ExposureController;
import dev.isaacwell.kasl.exposure.internal.ExposureRepository;
import dev.isaacwell.kasl.exposure.internal.ExposureRequestConfirmation;
import dev.isaacwell.kasl.exposure.internal.ExposureScheduledJobs;
import dev.isaacwell.kasl.files.internal.BodySaveCheck;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.ServerKeys;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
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

/**
 * 개인정보 노출 예방의 자동 구성 (개인정보 보호법 제34조의2 ①). 모든 사이트의 의무라 선택 모듈이 아니라 코어에 둔다. 관리자 본문 저장의 경고({@link BodySaveCheck}), 메뉴 "개인정보
 * 노출 점검", 점검 알림, 밤마다의 점검(02:40, 스케줄러가 켜진 앱 모드에서만 돈다)을 켠다. 관리 API는 웹 서버가 뜨는 앱 모드에서만 켜진다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslContentAutoConfiguration.class,
        KaslAuthAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, JdbcClient.class, ServerKeys.class, Publishing.class})
class KaslExposureAutoConfiguration {

    /** 글 내용의 키 있는 해시의 용도. */
    static final String CONTENT_KEY_PURPOSE = "kasl.exposure.content";

    /** 종류 이름의 규칙. 파일 소유자·감사 기록의 종류와 같다. */
    private static final Pattern TYPE = Pattern.compile("[a-z][a-z0-9-]{0,49}");

    /** "개인정보 노출 점검" 메뉴의 순서: 개인정보 묶음에서 정보주체 요구(30) 다음이다. */
    static final int MENU_ORDER = 35;

    /** "개인정보 노출 점검" 메뉴(개인정보 처리 메뉴). */
    @Bean
    AdminMenu exposureMenu() {
        return AdminMenu.core(ExposureFeature.MENU, "kasl.exposure.menu", AdminMenuGroup.PRIVACY,
                PermissionAction.VIEW, PermissionAction.UPDATE)
                .withPersonalData()
                .withOrder(MENU_ORDER);
    }

    @Bean
    ExposureService exposures(JdbcClient jdbcClient, ContentTypes contentTypes, ObjectProvider<ExposureSource> sources,
            Publishing publishing, EntityManager entityManager, AuditLog auditLog, ServerKeys serverKeys,
            PlatformTransactionManager transactionManager, Clock clock, ContentPurges purges,
            ObjectProvider<RetentionHolds> retentionHolds, MessageSource messages,
            ObjectProvider<ExposureAuthorNotifier> authorNotifier) {
        return new ExposureService(new ExposureRepository(jdbcClient), contentTypes, () -> sources.orderedStream()
                .toList(), publishing, entityManager, auditLog, new KeyedHasher(serverKeys, CONTENT_KEY_PURPOSE),
                ExposureService.allowSealer(serverKeys),
                new ExposureRequestConfirmation(), new TransactionTemplate(transactionManager), clock, purges,
                retentionHolds::getIfAvailable, messages, authorNotifier::getIfAvailable);
    }

    /** 마스터 키를 변경해도 허용 값을 계속 허용한다. */
    @Bean
    RekeyTargetProvider exposureRekeyTargets(ServerKeys serverKeys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        RekeyTarget target = SealedColumn.of(ExposureService.allowSealer(serverKeys),
                "kasl.rekey.target.exposure-allow")
                .column("kasl.exposure_allow_value", "value_sealed")
                .context(row -> ExposureService.ALLOW_SEAL_CONTEXT)
                .build(jdbcClient, transactionManager);
        return () -> List.of(target);
    }

    /** 시작 검사: 모듈·사이트가 등록한 종류의 이름이 규칙에 맞고 겹치지 않는지, 표시 이름의 문구가 있는지, 삭제 방법({@code ExposureDeletion})의 메뉴와 문구가 있는지. */
    @Bean
    SmartInitializingSingleton exposureDeletionCheck(ExposureService exposures, AdminMenus menus,
            ContentTypes contentTypes,
            ObjectProvider<ExposureSource> sources, MessageSource messages) {
        return () -> {
            List<ExposureSource> registered = sources.orderedStream()
                    .toList();
            requireDistinctTypes(contentTypes, registered);
            requireNames(registered, messages);
            exposures.requireDeletions(menus);
        };
    }

    /** 이름이 겹치면 한 종류의 점검이 다른 종류의 이어 볼 자리와 결과를 덮어쓴다. */
    static void requireDistinctTypes(ContentTypes contentTypes, List<ExposureSource> sources) {
        Set<String> types = new HashSet<>();
        for (ExposureSource source : sources) {
            if (!types.add(source.type()) || contentTypes.find(source.type())
                    .isPresent()) {
                throw new IllegalStateException("같은 이름의 노출 점검 종류나 콘텐츠 종류가 이미 있습니다: " + source.type()
                        + ". ExposureSource 빈마다 다른 이름을 사용하고, 콘텐츠 종류(ContentType)는 KASL이 스스로 점검하므로 따로 등록하지 마세요");
            }
        }
    }

    /** 이름이 규칙에 맞지 않으면 찾은 글을 기록하지 못하고, 문구가 없으면 화면과 작성자에게 보내는 메일에 메시지 키가 그대로 보인다. */
    static void requireNames(List<ExposureSource> sources, MessageSource messages) {
        for (ExposureSource source : sources) {
            if (!TYPE.matcher(source.type())
                    .matches()) {
                throw new IllegalStateException("노출 점검 종류의 이름이 규칙에 맞지 않습니다: " + source.type()
                        + ". ExposureSource.type()은 소문자로 시작하고 소문자, 숫자, 붙임표만 쓰세요(50자까지)");
            }
            if (messages.getMessage(source.nameKey(), null, null, KaslLocales.ADMIN_LOCALE) == null) {
                throw new IllegalStateException("노출 점검 종류 " + source.type() + "의 표시 이름이 문구 사전에 없습니다. "
                        + "사이트 사전(messages/site…)에 문구를 두세요: " + source.nameKey());
            }
        }
    }

    /** 관리자 본문 저장 전의 경고: 제목·본문에 노출 후보가 있으면 확인을 받는다. */
    @Bean
    BodySaveCheck exposureBodySaveCheck(ExposureService exposures) {
        return exposures::checkContentWrite;
    }

    /** 점검 알림: 처리하지 않은 "확실" 행, 작성자가 고친 글, 멈춘 점검, 다가왔거나 지난 처리 기한. 노출 점검 메뉴의 담당자도 본다. */
    @Bean
    ReviewAlertProvider exposureAlertProvider(ExposureService exposures) {
        return ReviewAlertProvider.of(ExposureReviewAlertType.class, exposures::reviewAlerts);
    }

    @Bean
    ExposureScheduledJobs exposureScheduledJobs(ExposureService exposures) {
        return new ExposureScheduledJobs(exposures);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        ExposureController exposureController(ExposureService exposures) {
            return new ExposureController(exposures);
        }
    }
}
