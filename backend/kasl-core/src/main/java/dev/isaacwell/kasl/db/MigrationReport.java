package dev.isaacwell.kasl.db;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 스키마 변경 실행 결과.
 *
 * @param stages
 *            실행한 단계(코어 → 선택 모듈 → 사이트 순서)
 * @param maintenance
 *            점검 표시가 있는 파일을 적용해 잠금 대기 한도를 풀고 실행했는지
 */
public record MigrationReport(List<Stage> stages, boolean maintenance) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public MigrationReport {
        stages = List.copyOf(stages);
    }

    /**
     * 적용한 파일 수의 합.
     */
    public int migrationsExecuted() {
        int total = 0;
        for (Stage stage : stages) {
            total += stage.migrationsExecuted();
        }
        return total;
    }

    /**
     * 한 단계의 결과.
     *
     * @param name
     *            단계 이름({@code core}, 모듈 이름, {@code site})
     * @param historyTable
     *            스키마 이름을 붙인 이력 테이블
     * @param migrationsExecuted
     *            이번에 적용한 파일 수
     * @param schemaVersion
     *            실행 뒤의 버전. 적용한 것이 하나도 없으면 {@code null}
     */
    public record Stage(String name, String historyTable, int migrationsExecuted, @Nullable String schemaVersion) {
    }
}
