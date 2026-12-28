package dev.isaacwell.kasl.auth.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 인증 영역의 예약 작업: 오래 쓰지 않은 로그인 IP 정리, 기한이 지난 링크 토큰 정리.
 */
public class AuthScheduledJobs {

    private final AdminLoginIps loginIps;

    private final AdminTokens tokens;

    /**
     * @param loginIps
     *            로그인한 적 있는 IP
     * @param tokens
     *            링크 토큰
     */
    public AuthScheduledJobs(AdminLoginIps loginIps, AdminTokens tokens) {
        this.loginIps = loginIps;
        this.tokens = tokens;
    }

    /**
     * 매일 04:41: 기한이 지난 지 30일이 넘은 링크 토큰(초대, 재설정, 기기 추가, 이메일 확인, 복구 확인)을 지운다.
     */
    @Scheduled(cron = "0 41 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.auth.token.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeTokens() {
        tokens.purgeExpired();
    }

    /**
     * 매일 04:37: 180일 동안 쓰지 않은 로그인 IP를 지운다(방문자 IP가 필요 이상 오래 남지 않게).
     */
    @Scheduled(cron = "0 37 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.auth.login-ip.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void purgeLoginIps() {
        loginIps.purgeOld();
    }
}
