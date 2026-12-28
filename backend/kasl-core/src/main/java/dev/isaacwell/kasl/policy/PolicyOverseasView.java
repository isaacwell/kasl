package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 처리방침을 시행하면 공개 폼이 안내할 국외 이전. 시행하는 관리자가 본문의 국외 이전 항목과 비교해 본다.
 *
 * @param answered
 *            국외 이전 질문에 모두 답했는지. 아니면 시행할 수 없고 아래 목록은 비었다
 * @param transfers
 *            국외 이전들. 국외로 이전하지 않으면 빈 목록
 * @param forms
 *            국외 이전을 안내할 공개 폼. 이전이 닿는 폼이 없으면 빈 목록
 */
@ModuleApi
public record PolicyOverseasView(boolean answered, List<PolicyOverseasTransfer> transfers,
        List<PolicyOverseasForm> forms) {

    /** 목록을 고칠 수 없게 복사한다. */
    public PolicyOverseasView {
        transfers = List.copyOf(transfers);
        forms = List.copyOf(forms);
    }

    /**
     * 국외 이전 하나(한국어 글).
     *
     * @param use
     *            용도: {@code backup}, {@code records}, {@code hosting}, {@code relay}, {@code mail}, {@code other}
     * @param recipient
     *            이전받는 자의 이름
     * @param contact
     *            이전받는 자의 연락처
     * @param country
     *            이전되는 국가
     * @param whenHow
     *            이전하는 시기와 방법
     * @param purpose
     *            이전받는 자의 이용 목적
     * @param retention
     *            이전받는 자의 보유·이용 기간
     */
    public record PolicyOverseasTransfer(String use, String recipient, String contact, String country, String whenHow,
            String purpose, String retention) {
    }

    /**
     * 국외 이전을 안내할 공개 폼.
     *
     * @param name
     *            폼의 이름
     * @param consent
     *            방문자에게 국외 이전 동의를 받는지. 거짓이면 동의 없이 안내만 한다
     */
    public record PolicyOverseasForm(String name, boolean consent) {
    }
}
