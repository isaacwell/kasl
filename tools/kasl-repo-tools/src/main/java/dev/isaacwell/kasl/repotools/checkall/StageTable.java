package dev.isaacwell.kasl.repotools.checkall;

import java.nio.file.Path;

/**
 * 단계마다 할 일. 실제 검사({@link RealStages}), 자기 검사용 가짜 단계({@link FakeDirStages}), 테스트의 가짜 단계가 이것을 바꿔 낀다.
 */
interface StageTable {

    /** 단계 하나의 일. 종료 코드를 돌려준다: 0 통과, 77 단계 전체를 건너뜀(이유는 {@code SKIPPED:} 줄로), 그 밖은 실패. */
    @FunctionalInterface
    interface StageJob {
        int run(StageIo io) throws Exception;
    }

    /** 통과한 단계의 기록에서 "돌지 않은 검사"를 고정값과 비교한다({@code check expected}). */
    @FunctionalInterface
    interface ExpectedCheck {

        /**
         * 비교하고 결과를 기록 끝에 붙인다.
         *
         * @param name
         *            고정값의 이름({@link Stages#expectedName})
         * @param log
         *            단계의 기록. 결과는 이 끝에 붙인다
         * @return 0 같음, 그 밖은 단계를 실패로
         */
        int check(StageIo io, String name, Path log, Path expectedFile) throws Exception;
    }

    /**
     * 단계의 일.
     *
     * @param workers
     *            대기열이 정한 브라우저 일꾼 수(화면 E2E 작업). 일꾼이 없는 단계는 0
     */
    StageJob job(String step, Options options, int workers);

    /** 준비의 일. */
    StageJob prepare(Stages.PrepareParts parts);

    /** 통과한 단계 뒤에 고정값과 비교하는 일. */
    ExpectedCheck expected();
}
