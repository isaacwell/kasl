package dev.isaacwell.kasl.repotools.taskqueue;

import java.util.Locale;

/**
 * 작업 하나가 쓰는 자원. macOS·Windows에서는 앱 JVM, Playwright 테스트 러너, Vite가 이 PC에서 돌고 브라우저와 DB는 podman machine 안에서 돌므로 메모리를 둘로 나눠
 * 적는다. 둘 다 이 PC의 메모리에서 나가므로 예산은 합을 보고, 컨테이너 몫만 머신 크기로 한 번 더 묶는다({@link Budget#fits}).
 *
 * @param cpu
 *            코어 수
 * @param hostGb
 *            이 PC 메모리(GB)
 * @param containerGb
 *            컨테이너 메모리(GB)
 */
public record Cost(double cpu, double hostGb, double containerGb) {

    /** 아무것도 쓰지 않는다. */
    public static final Cost ZERO = new Cost(0, 0, 0);

    public Cost {
        if (cpu < 0 || hostGb < 0 || containerGb < 0) {
            throw new IllegalArgumentException("자원은 0 이상입니다: " + cpu + ", " + hostGb + ", " + containerGb);
        }
    }

    public Cost plus(Cost other) {
        return new Cost(cpu + other.cpu, hostGb + other.hostGb, containerGb + other.containerGb);
    }

    public Cost minus(Cost other) {
        // 더한 것을 다시 빼며 생기는 아주 작은 음수는 0으로
        return new Cost(Math.max(0, cpu - other.cpu), Math.max(0, hostGb - other.hostGb),
                Math.max(0, containerGb - other.containerGb));
    }

    public Cost times(int count) {
        return new Cost(cpu * count, hostGb * count, containerGb * count);
    }

    /** 메모리 합(리눅스처럼 두 메모리가 같은 곳에서 나갈 때). */
    public double totalGb() {
        return hostGb + containerGb;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "CPU %.1f, 이 PC %.2fGB, 컨테이너 %.2fGB", cpu, hostGb, containerGb);
    }
}
