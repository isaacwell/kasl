package dev.isaacwell.kasl.repotools.checklaws;

import java.time.LocalDate;
import java.util.List;

import dev.isaacwell.kasl.repotools.checkpins.Http;

/** 법령·행정규칙의 현행 버전과 시행 예정을 알려 주는 바깥 출처. 테스트는 가짜를 넣는다. */
@FunctionalInterface
public interface LawSource {

    /**
     * 버전 하나.
     *
     * @param number
     *            공포(발령)번호(앞의 0은 뺀다)
     * @param promulgated
     *            공포(발령)일
     * @param effective
     *            시행일
     */
    record Version(String number, LocalDate promulgated, LocalDate effective) {
    }

    /**
     * 그 자료의 현행 버전과, 출처가 알려 주면 시행 예정. 비어 있지 않다.
     *
     * @throws Http.Unreachable
     *             확인하지 못함(닿지 못함, 인증 실패, 찾지 못함, 읽지 못하는 응답)
     */
    List<Version> versions(LawList.Row row);
}
