package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.retention.HoldSnapshot;
import dev.isaacwell.kasl.retention.HoldSnapshotSource;
import dev.isaacwell.kasl.retention.MemberAuthored;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.List;
import java.util.Optional;

/**
 * 테스트용 보류 종류({@code RetentionHoldType.of(…)})에 넘기는 대상 찾기와 사본을 내주는 쪽. 실제 기능의 종류는 쓰지 않는다: 기능은 대상의 저장된 내용을 뜨는 쪽을 만들고
 * {@link HoldSnapshotContractTest}로 확인한다.
 */
public final class TestHoldSnapshots {

    private TestHoldSnapshots() {
    }

    /** 대상이 늘 없다고 답한다(법적 근거의 보류는 400으로 거절된다). 찾기나 선언만 보는 테스트에 쓴다. */
    public static HoldSnapshotSource none() {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                return Optional.empty();
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.none("테스트용 종류");
            }
        };
    }

    /** 찾을 대상이 없는 대상 찾기. 찾기를 보지 않는 테스트의 종류에 쓴다. */
    public static RetentionHoldTargetSearch noTargets() {
        return new RetentionHoldTargetSearch() {

            @Override
            public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
                return PageResponse.of(List.of(), page, 0);
            }

            @Override
            public Optional<RetentionHoldCandidate> find(long id) {
                return Optional.empty();
            }
        };
    }

    /** 어느 대상이든 번호를 적은 칸 하나로 뜬다. 대상의 저장소가 없는 테스트용 종류에 법적 근거의 보류를 걸 때 쓴다. */
    public static HoldSnapshotSource anyTarget() {
        return new HoldSnapshotSource() {

            @Override
            public Optional<HoldSnapshot> snapshot(long targetId) {
                return Optional.of(HoldSnapshot.of(List.of(new RetainedField("kasl.retention.field.record",
                        "{\"id\":" + targetId + "}")), null, null));
            }

            @Override
            public MemberAuthored memberAuthored() {
                return MemberAuthored.none("테스트용 종류");
            }
        };
    }
}
