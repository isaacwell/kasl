package dev.isaacwell.kasl.test.sharedfixture.jobs;

import java.util.Optional;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/** 반환형이 다른 예약 작업. */
public class LockedJobs {

    /** 허용. */
    @SchedulerLock(name = "site.example.void")
    public void runVoid() {
    }

    /** 허용: 잠금을 얻지 못하면 빈 값이다. */
    @SchedulerLock(name = "site.example.optional")
    public Optional<Integer> runOptional() {
        return Optional.of(1);
    }

    /** 허용: 잠금을 얻지 못하면 null이다. */
    @SchedulerLock(name = "site.example.boxed")
    public Integer runBoxed() {
        return 1;
    }

    /** 위반. */
    @SchedulerLock(name = "site.example.int")
    public int runCount() {
        return 1;
    }

    /** 잠금이 없으면 대상이 아니다. */
    public int count() {
        return 1;
    }
}
