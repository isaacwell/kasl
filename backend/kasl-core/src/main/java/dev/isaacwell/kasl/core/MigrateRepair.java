package dev.isaacwell.kasl.core;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationRepairPlan;
import dev.isaacwell.kasl.db.internal.MigrateModeConfiguration;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.ops.OpsExitCode;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.Banner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 실패한 스키마 변경의 뒷정리 ({@code --kasl.mode=migrate-repair}). 서버에서는 {@code kasl-cmd <사이트> migrate-repair --reason=…}로 부른다.
 *
 * <ul>
 * <li>{@code migrate} 모드와 같은 작은 컨텍스트로 {@code migrator} 계정을 쓴다(앱 계정은 이력 테이블을 고칠 수 없다).
 * <li>{@code --reason}이 꼭 있어야 한다. 모르는 인자, 값을 붙인 {@code --dry-run}은 사용법 오류(2)다.
 * <li>먼저 계획(지울 실패 행과 색인, 손대지 않는 것)을 쓴다. {@code --dry-run}이면 거기서 끝난다.
 * <li>실제로 지우는 것은 <b>점검 모드에서만</b> 한다: 점검 표시 파일({@code kasl.maintenance.marker})이 없으면 아무것도 하지 않고 2로 끝난다. 실패한 배포는 점검 모드를 켜
 * 둔 채 끝나므로 평소 운영 중에는 돌지 않는다.
 * <li>시작과 끝을 감사 로그에 남긴다({@link KaslMigrator#repair(String)}).
 * <li>출력 문구는 다른 서버 명령({@code OpsRunner})처럼 코어 사전의 {@code kasl.ops.migrate-repair.*} 키다. 사용법 오류는 컨텍스트를 띄우기 전에 알려야 하므로
 * 사전을 직접 읽는다.
 * </ul>
 */
final class MigrateRepair {

    private static final String REASON = "reason";

    private static final String DRY_RUN = "dry-run";

    private static final String KEY = "kasl.ops.migrate-repair.";

    /** 서버 명령의 출력은 한국어다({@code OpsRunner}와 같다). */
    private static final Locale LOCALE = Locale.KOREAN;

    private static final Logger log = LoggerFactory.getLogger(MigrateRepair.class);

    private MigrateRepair() {
    }

    private static ResourceBundleMessageSource createMessages() {
        ResourceBundleMessageSource messages = new KaslMessageSource();
        messages.setBasenames(CoreMessages.BASENAMES.toArray(String[]::new));
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return messages;
    }

    private static String text(ResourceBundleMessageSource messages, String name, Object... args) {
        String key = KEY + name;
        String text = messages.getMessage(key, args, key, LOCALE);
        return text == null ? key : text;
    }

    /**
     * 인자를 확인하고 계획을 쓴 뒤, 미리 보기가 아니고 점검 모드이면 뒷정리를 한다.
     *
     * @param out
     *            계획과 결과를 쓸 곳(운영에서는 표준 출력)
     * @param args
     *            {@code main}이 받은 인자
     * @return 종료 코드. 성공(할 일이 없음 포함) 0, 실패 1, 사용법 오류나 점검 모드가 아님 2
     */
    static int run(PrintStream out, String... args) {
        ResourceBundleMessageSource messages = createMessages();
        ApplicationArguments arguments = new DefaultApplicationArguments(args);
        String reason = null;
        boolean dryRun = false;
        for (String name : arguments.getOptionNames()) {
            if (name.contains(".")) {
                continue;
            }
            List<String> values = arguments.getOptionValues(name);
            if (REASON.equals(name) && values != null && values.size() == 1) {
                reason = values.get(0)
                        .strip();
            } else if (DRY_RUN.equals(name) && values != null && values.isEmpty()) {
                dryRun = true;
            } else {
                out.println(text(messages, "unknown-option", name));
                return OpsExitCode.USAGE;
            }
        }
        if (!arguments.getNonOptionArgs()
                .isEmpty()) {
            out.println(text(messages, "unknown-arguments", String.join(" ", arguments.getNonOptionArgs())));
            return OpsExitCode.USAGE;
        }
        if (reason == null || reason.isEmpty()) {
            out.println(text(messages, "reason-required"));
            return OpsExitCode.USAGE;
        }
        SpringApplication application = new SpringApplication(MigrateModeConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        try (ConfigurableApplicationContext context = application.run(args)) {
            KaslMigrator migrator = context.getBean(KaslMigrator.class);
            MigrationRepairPlan plan = migrator.planRepair();
            print(out, messages, plan);
            if (plan.isEmpty()) {
                out.println(text(messages, "nothing"));
                return OpsExitCode.OK;
            }
            if (dryRun) {
                out.println(text(messages, "dry-run"));
                return OpsExitCode.OK;
            }
            Path marker = context.getBean(KaslProperties.class)
                    .maintenance()
                    .marker();
            if (!inMaintenance(marker)) {
                out.println(text(messages, "maintenance-required"));
                return OpsExitCode.USAGE;
            }
            migrator.repair(reason);
            out.println(text(messages, "done"));
            return OpsExitCode.OK;
        } catch (RuntimeException e) {
            log.error("실패한 스키마 변경을 정리하지 못했습니다", e);
            out.println(text(messages, "failed", String.valueOf(e.getMessage())));
            return OpsExitCode.FAILED;
        }
    }

    private static boolean inMaintenance(@Nullable Path marker) {
        return marker != null && Files.isRegularFile(marker);
    }

    private static void print(PrintStream out, ResourceBundleMessageSource messages, MigrationRepairPlan plan) {
        for (MigrationRepairPlan.Failure failure : plan.failures()) {
            out.println(text(messages, "plan.failure", failure.historyTable(), failure.installedRank(), failure
                    .version(), failure.script()));
            for (String index : failure.dropIndexes()) {
                out.println("  " + text(messages, "plan.drop-index", index));
            }
            for (String index : failure.keptIndexes()) {
                out.println("  " + text(messages, "plan.keep-index", index));
            }
        }
        for (String index : plan.otherInvalidIndexes()) {
            out.println(text(messages, "plan.other-invalid", index));
        }
    }
}
