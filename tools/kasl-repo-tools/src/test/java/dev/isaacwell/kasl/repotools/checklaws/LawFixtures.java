package dev.isaacwell.kasl.repotools.checklaws;

import java.util.Arrays;
import java.util.List;

/** 법령 확인 테스트가 함께 쓰는 기준 자료. */
final class LawFixtures {

    /** 법률 하나(시행 예정 하나)와 안내서 하나. 원문을 대조한 날은 2027-01-12. */
    static final String LAWS = """
            # 주석
            R-PIPA    law    id=011357 no=21445    ef=2026-09-11 checked=2027-01-12 at=README.md name=개인정보 보호법
              next ef=2027-03-09 no=21445 todo=제2조를 봅니다
            R-PRIV-G  guide  id=-      no=2026.4   ef=-          checked=2027-01-12 cite=작성지침( at=README.md name=작성지침
            """;

    private LawFixtures() {
    }

    static List<LawList.Row> rows(String text) {
        return LawList.parse(Arrays.asList(text.split("\n")));
    }
}
