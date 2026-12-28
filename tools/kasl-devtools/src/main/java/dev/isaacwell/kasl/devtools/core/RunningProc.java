package dev.isaacwell.kasl.devtools.core;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;

/**
 * {@link Proc#start()}로 띄운 프로세스. 끝나면 {@link Cleanups}의 목록에서 저절로 빠진다.
 */
public final class RunningProc {

    private final Process process;
    private final String display;
    private final Proc.Pump out;
    private final Proc.Pump err;
    private final @Nullable Duration timeout;
    private final Cleanups.Registration registration;
    private final Cleanups cleanups;

    RunningProc(Process process, String display, Proc.Pump out, Proc.Pump err, @Nullable Duration timeout,
            Cleanups.Registration registration, Cleanups cleanups) {
        this.process = process;
        this.display = display;
        this.out = out;
        this.err = err;
        this.timeout = timeout;
        this.registration = registration;
        this.cleanups = cleanups;
    }

    public long pid() {
        return process.pid();
    }

    public ProcessHandle handle() {
        return process.toHandle();
    }

    /**
     * 살아 있는지. Windows에서는 {@link ProcessTree#kill}이 끝났다고 본 직후에도 {@link Process#isAlive()}가 잠깐 {@code true}일 수 있다(같은
     * 프로세스를 pid로 본 {@link ProcessHandle}은 이미 끝났다고 한다). 그때는 {@link Process}도 끝났다고 볼 때까지 조금 기다린다.
     */
    public boolean isAlive() {
        if (!process.isAlive()) {
            return false;
        }
        if (process.toHandle()
                .isAlive()) {
            return true;
        }
        try {
            return !process.waitFor(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return process.isAlive();
        }
    }

    /** 끝날 때까지 기다린다. {@link Proc#timeout(Duration)}이 있으면 그만큼만 기다리고 끈다. */
    public ProcResult waitFor() {
        try {
            boolean timedOut = false;
            if (timeout == null) {
                process.waitFor();
            } else if (!process.waitFor(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
                timedOut = true;
                ProcessTree.kill(process.toHandle(), cleanups.processGrace());
                process.waitFor();
            }
            return finish(timedOut);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            stop(cleanups.processGrace());
            throw new DevToolException(Exit.FAIL, "기다리는 중에 중단되었습니다: " + display);
        }
    }

    /** 정한 시간만큼만 기다린다. 그 안에 끝나지 않으면 비어 있다(프로세스는 그대로 둔다). */
    public Optional<ProcResult> waitFor(Duration limit) {
        try {
            if (!process.waitFor(limit.toNanos(), TimeUnit.NANOSECONDS)) {
                return Optional.empty();
            }
            return Optional.of(finish(false));
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            return Optional.empty();
        }
    }

    /**
     * 정리 목록에서 뺀다: 이 도구가 끝나도 프로세스는 그대로 돈다. 앱을 띄워 두고 끝나는 명령({@code start})이 쓴다. 출력을 파일로 보내거나 버리는 프로세스만 뗀다(모으기·tee는 이 도구가
     * 끝나면 끊긴다).
     */
    public void detach() {
        registration.close();
    }

    /** 하위 프로세스까지 끈다(TERM, {@code grace} 뒤 KILL). */
    public void stop(Duration grace) {
        ProcessTree.kill(process.toHandle(), grace);
        registration.close();
    }

    private ProcResult finish(boolean timedOut) throws InterruptedException {
        String stdout = out.text();
        String stderr = err.text();
        registration.close();
        int code = timedOut ? Exit.TIMEOUT : process.exitValue();
        return new ProcResult(display, code, stdout, stderr, timedOut);
    }
}
