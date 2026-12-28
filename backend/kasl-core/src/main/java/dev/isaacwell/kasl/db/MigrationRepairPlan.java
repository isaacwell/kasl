package dev.isaacwell.kasl.db;

import java.util.List;

/**
 * 실패한 스키마 변경의 뒷정리 계획 ({@code migrate-repair}). {@link KaslMigrator#planRepair()}가 DB를 읽어 만들고, 실행도 이 계획대로만 한다.
 *
 * @param failures
 *            이력 테이블의 실패 행 하나마다 할 일
 * @param otherInvalidIndexes
 *            실패한 파일이 만든 것이 아닌, 쓸 수 없는(INVALID) 색인. 손대지 않고 알리기만 한다
 */
public record MigrationRepairPlan(List<Failure> failures, List<String> otherInvalidIndexes) {

    /**
     * @param failures
     *            실패 행마다 할 일
     * @param otherInvalidIndexes
     *            손대지 않는 INVALID 색인
     */
    public MigrationRepairPlan {
        failures = List.copyOf(failures);
        otherInvalidIndexes = List.copyOf(otherInvalidIndexes);
    }

    /**
     * 할 일이 없는지(실패 행이 없다).
     */
    public boolean isEmpty() {
        return failures.isEmpty();
    }

    /**
     * 이력 테이블의 실패 행 하나와 그 파일이 남긴 색인.
     *
     * @param stage
     *            단계 이름({@code core}, 모듈 이름, {@code site})
     * @param historyTable
     *            이력 테이블({@code 스키마.테이블})
     * @param installedRank
     *            실패 행의 {@code installed_rank}. 지울 때 이 값과 {@code NOT success}를 함께 본다
     * @param version
     *            실패한 파일의 버전
     * @param script
     *            실패한 파일의 이름
     * @param dropIndexes
     *            지울 색인: 그 파일이 {@code CREATE INDEX CONCURRENTLY}로 만들려던 것 중 INVALID로 남은 것({@code 스키마.이름})
     * @param keptIndexes
     *            그 파일이 만들려던 색인 중 쓸 수 있는(VALID) 상태라 남겨 두는 것. 다시 실행하면 "이미 있다"로 실패할 수 있어 알린다
     */
    public record Failure(String stage, String historyTable, int installedRank, String version, String script,
            List<String> dropIndexes, List<String> keptIndexes) {

        /**
         * @param stage
         *            단계 이름
         * @param historyTable
         *            이력 테이블
         * @param installedRank
         *            실패 행의 순번
         * @param version
         *            버전
         * @param script
         *            파일 이름
         * @param dropIndexes
         *            지울 INVALID 색인
         * @param keptIndexes
         *            남겨 두는 VALID 색인
         */
        public Failure {
            dropIndexes = List.copyOf(dropIndexes);
            keptIndexes = List.copyOf(keptIndexes);
        }
    }
}
