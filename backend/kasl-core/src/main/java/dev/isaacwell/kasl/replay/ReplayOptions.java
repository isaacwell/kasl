package dev.isaacwell.kasl.replay;

import java.time.Instant;
import java.util.Set;

/**
 * 다시 적용 실행의 조건.
 *
 * @param since
 *            이 시각부터(포함) 쓴 기록을 적용한다. 기록의 시각은 커밋 직전에 찍히므로, 백업을 시작한 시각보다 조금 앞선 값을 준다. 복원한 뒤 앱을 다시 띄우기 전에는 처리기가 여러 번 실행해도
 *            안전하므로 앞당겨도 해가 없다
 * @param dryRun
 *            적용하지 않고 무엇을 적용할지만 본다
 * @param excludes
 *            뺄 기록. 기록의 표시({@link ReplayRecord#id()})나 종류({@link ReplayRecord#kind()})
 * @param reapply
 *            이 DB에서 다시 적용을 끝낸 시각보다 앞선 기록도 적용한다. 복원한 뒤 앱을 아직 띄우지 않았을 때만 안전하다
 * @param afterAppStart
 *            이 DB로 앱이 가동을 시작한 시각보다 앞선 기록도 적용한다. 앱이 돈 뒤에는 옛 기록의 id를 새 대상이 받았을 수 있다: 적용할 기록을 사람이 하나씩 확인했을 때만 쓴다
 */
public record ReplayOptions(Instant since, boolean dryRun, Set<String> excludes, boolean reapply,
        boolean afterAppStart) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public ReplayOptions {
        excludes = Set.copyOf(excludes);
    }

    /**
     * 끝낸 시각보다 앞선 기록은 적용하지 않는 보통의 조건.
     */
    public ReplayOptions(Instant since, boolean dryRun, Set<String> excludes) {
        this(since, dryRun, excludes, false, false);
    }

    /**
     * 앱이 가동을 시작한 시각보다 앞선 기록은 적용하지 않는 조건.
     */
    public ReplayOptions(Instant since, boolean dryRun, Set<String> excludes, boolean reapply) {
        this(since, dryRun, excludes, reapply, false);
    }
}
