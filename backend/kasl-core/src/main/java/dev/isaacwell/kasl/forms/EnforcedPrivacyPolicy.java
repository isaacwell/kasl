package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 지금 시행 중인 처리방침의 버전 번호와 거기에 적힌 국외 이전을 알려 주는 자리. 공개 폼은 작성 중인 답이 아니라 이 값으로만 국외 이전을 안내하고, 동의를 받는 제출에 버전 번호를 함께 저장한다.
 *
 * <p>
 * 공개 폼이 처리방침 기능에 직접 기대지 않게 폼 쪽에 둔 작은 인터페이스다. 처리방침 기능({@code policy})이 빈으로 등록한다.
 */
@ModuleApi
@FunctionalInterface
public interface EnforcedPrivacyPolicy {

    /**
     * 시행 중인 처리방침. 없으면 {@code null}이고, 개인정보를 받는 폼은 제출을 받지 않는다.
     */
    @Nullable
    Current current();

    /**
     * 시행 중인 처리방침.
     *
     * @param version
     *            버전 번호
     * @param transfers
     *            시행할 때 고정한 국외 이전들. 국외로 이전하지 않으면 빈 목록
     */
    record Current(String version, List<OverseasTransfer> transfers) {

        /** 목록을 고칠 수 없게 복사한다. */
        public Current {
            transfers = List.copyOf(transfers);
        }
    }
}
