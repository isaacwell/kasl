package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 감사 로그 화면이 번호만 남은 사람을 이름으로 보이고, 이름·이메일로 찾게 하는 곳 하나. 회원 모듈이 회원({@code member})을 등록한다.
 *
 * <p>
 * 감사 기록은 회원의 이름을 남기지 않는다(개인정보를 기록에 더 퍼뜨리지 않는다). 최고관리자가 감사 로그를 볼 때만 지금의 이름을 찾아 붙인다. 탈퇴해 지운 사람은 이름이 없고 번호만 보인다. 저장 값은 바뀌지
 * 않는다.
 */
@ModuleApi
public interface AuditNameSource {

    /**
     * 이 곳이 아는 종류. 감사 기록의 대상 종류, 정보주체 참조의 앞부분({@code member:4}의 {@code member}), 행위자 종류의 소문자({@code member})로 쓴다.
     */
    String type();

    /**
     * 번호들의 지금 이름. 모르는(지운) 번호는 빠진다.
     */
    Map<Long, String> names(Collection<Long> ids);

    /**
     * 이름이나 이메일에 그 글이 들어 있는 번호들(최대 {@code limit}개).
     *
     * @param text
     *            찾는 글(앞뒤 공백을 뺀 것)
     */
    List<Long> search(String text, int limit);
}
