package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.autoconfigure.ConditionalOnAppMode;
import dev.isaacwell.kasl.commerce.internal.refund.CorrectionReplay;
import dev.isaacwell.kasl.commerce.internal.refund.ManualRefundReplay;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.commerce.internal.refund.UnappliedRefunds;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.MarkReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreCheck;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentReplayHandlers;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.retention.RetentionTables;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 백업에서 복원한 뒤에 같은 결제나 환급을 두 번 하지 않게 하는 구성. 정기 결제를 제공하지 않는 사이트에도 있다: 일회성 결제와 환급에도 필요하다.
 */
@Configuration(proxyBeanMethods = false)
class CommerceRestoreConfiguration {

    @Bean
    CommerceReplay commerceReplay(ReplayLog replayLog, JdbcClient jdbcClient, Clock clock) {
        return new CommerceReplay(replayLog, jdbcClient, clock);
    }

    @Bean
    RestoreGuard commerceRestoreGuard(JdbcClient jdbcClient, CommerceReplay replay, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new RestoreGuard(jdbcClient, replay, auditLog, transactionManager, clock);
    }

    @Bean
    RetentionTables commerceRestoreRetentionTables() {
        return RetentionTables.notHeld("복원의 감지와 자동 결제의 보류 상태: 행이 하나인 운영 상태이고 구매자의 정보가 없다",
                "kasl.commerce_restore_state");
    }

    /** 적용하지 못한 직접 환급: 구매자의 정보가 없고, 결제를 확인해 적용하거나 관리자가 확인하면 삭제한다. */
    @Bean
    RetentionTables commerceUnappliedRefundRetentionTables() {
        return RetentionTables.notHeld("복원한 뒤 적용을 기다리는 직접 환급의 금액과 주문 번호: 구매자의 정보가 없고 적용하거나 확인하면 삭제한다",
                "kasl.commerce_unapplied_refund");
    }

    /** 복원한 뒤 다시 적용을 실행하지 않고 앱을 시작한 것을 감지한다. */
    @Bean
    @ConditionalOnAppMode
    RestoreCheck commerceRestoreCheck(RestoreGuard guard) {
        return new RestoreCheck(guard);
    }

    /** 다시 적용을 마치면 정기 결제의 자동 결제를 보류한다. */
    @Bean
    ReplayFinisher commerceRestoreHold(RestoreGuard guard) {
        return new ReplayFinisher() {

            @Override
            public String name() {
                return "commerce-restore-hold";
            }

            @Override
            public void finish(ReplayReport report) {
                guard.finish(report);
            }
        };
    }

    @Bean
    ReplayHandler commercePaymentOpenReplay(AttemptStore attempts, Clock clock) {
        return new PaymentReplayHandlers.Open(attempts, clock);
    }

    @Bean
    ReplayHandler commercePaymentConfirmReplay(AttemptStore attempts) {
        return new PaymentReplayHandlers.Confirm(attempts);
    }

    @Bean
    ReplayHandler commerceManualRefundReplay(UnappliedRefunds refunds) {
        return new ManualRefundReplay(refunds);
    }

    @Bean
    ReplayHandler commerceCorrectionReplay(RefundStore refunds) {
        return new CorrectionReplay(refunds);
    }

    @Bean
    ReplayHandler commerceMarkReplay() {
        return new MarkReplay();
    }
}
