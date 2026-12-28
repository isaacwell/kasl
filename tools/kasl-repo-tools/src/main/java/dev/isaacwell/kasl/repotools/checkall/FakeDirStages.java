package dev.isaacwell.kasl.repotools.checkall;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 자기 검사용 가짜 단계({@code --selftest-fake}와 {@code KASL_CHECK_ALL_FAKE_DIR=<폴더>}): 단계마다 실제 명령 대신 {@code <폴더>/<단계>}를 실행한다.
 * 없는 단계는 아무것도 하지 않고 통과한다. 준비는 {@code <폴더>/prepare}. 대기열·{@code --fail-fast}·중단 신호를 실제 검사 없이 직접 돌려 볼 때 쓴다. JUnit 테스트는 이것
 * 대신 {@link StageTable}을 바꿔 끼운다.
 */
final class FakeDirStages implements StageTable {

    private final Path dir;

    FakeDirStages(Path dir) {
        this.dir = dir;
    }

    private StageJob script(String name) {
        Path script = dir.resolve(name);
        return io -> Files.isExecutable(script) ? io.exec(List.of(script.toString())) : 0;
    }

    @Override
    public StageJob job(String step, Options options, int workers) {
        return script(step);
    }

    @Override
    public StageJob prepare(Stages.PrepareParts parts) {
        return script(Stages.PREPARE);
    }

    @Override
    public ExpectedCheck expected() {
        return RealStages::checkExpected;
    }
}
