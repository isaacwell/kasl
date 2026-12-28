package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 정보주체 종류가 제공 동의의 기록을 사이트 안에 두는 자리 (개인정보 보호법 제17조 ① 1호·② 후단). 종류에 {@link DataSubjectKind#withConsents}로 붙인다. 회원 모듈의
 * {@code member}가 붙이고, 회원 가입·내 정보에서 목록 항목마다 동의 항목 {@link ProvisionRecipient#consentItem()}(버전
 * {@link ProvisionRecipient#consentVersion(int)})을 받는다.
 *
 * <p>
 * 이 자리가 있는 종류만 제공받는 자 목록에서 "동의를 받는 곳: 이 사이트의 회원 가입·내 정보"를 고를 수 있다. 코어는 대장의 회차를 적을 때 이 자리로 묻는다: 고른 사람은 제공한 날 그 항목의 그날
 * 버전에 동의한 상태였는지, 묶음은 기준일에 동의한 상태였던 사람만 남긴다(동의하지 않은 사람은 빠지고 직접 고르면 400). 본인 열람의 계속 제공 줄도 이 자리의 동의 기간으로 만든다. 이 자리 없이 동의
 * 항목만 받거나, 이 자리를 붙이고 동의 항목을 받지 않으면 동의 없이 주게 되므로 짝을 구현하는 모듈이 둘을 함께 한다. 앱 시작 때 동의 근거의 목록 항목이 있는데 그 종류에 이 자리가 없으면 시작하지
 * 않는다.
 */
@ModuleApi
public interface ProvisionConsentCheck {

    /**
     * 그날 끝(한국 시간 자정 직전)에 그 항목의 그 버전에 동의한 상태였던 사람.
     *
     * @param item
     *            동의 항목의 이름({@code provision-<목록 id>})
     * @param version
     *            그날의 버전({@code r<버전>})
     * @param ids
     *            물을 기록의 id
     * @param day
     *            제공한 날이나 묶음의 기준일
     * @return 동의한 상태였던 id
     */
    Set<Long> agreedOn(String item, String version, Collection<Long> ids, LocalDate day);

    /**
     * 그 사람의 그 항목 동의 기간(버전과 관계없이, 동의한 때 순서). 본인 열람의 계속 제공 줄에 쓴다.
     *
     * @param id
     *            기록의 id
     * @param item
     *            동의 항목의 이름
     */
    List<ConsentPeriod> periods(long id, String item);

    /**
     * 동의 기간 하나.
     *
     * @param version
     *            동의한 버전
     * @param agreedAt
     *            동의한 때
     * @param withdrawnAt
     *            철회했거나 새 버전으로 바꾼 때. 지금도 동의한 상태면 {@code null}
     */
    record ConsentPeriod(String version, Instant agreedAt, @Nullable Instant withdrawnAt) {
    }
}
