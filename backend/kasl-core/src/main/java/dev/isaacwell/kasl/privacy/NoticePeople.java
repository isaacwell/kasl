package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import dev.isaacwell.kasl.privacy.PrivacyIncident.Notice;

/**
 * 이메일 통지 하나에서 앞선 통지와 비교해 센 사람 수. 메일을 보낼 때 한 번 세어 통지 기록에 남긴다: 받은 사람의 표는 탈퇴나 파기로 줄어들기 때문이다. 수만 있고 누구인지는 없다.
 *
 * @param firstNoticed
 *            이 경로의 앞선 통지를 받은 적이 없는 사람 수. 한 경로에서 이 수를 모두 더하면 서로 다른 사람의 수다
 * @param firstBreachNoticed
 *            이 경로에서 개인정보가 유출됐다는 글(유출 통지, 유출됐다고 적은 추가 통지)을 이번에 처음 받은 사람 수. 다른 글이면 0이다. 신고 대상인지는 유출된 사람의 수로 판단하므로(시행령
 *            제40조 ① 1호) 유출 가능성이나 유출되지 않음을 알린 사람과 따로 센다
 */
@ModuleApi
public record NoticePeople(int firstNoticed, int firstBreachNoticed) {

    /**
     * 이번에 받는 사람을 앞선 통지와 비교해 센다.
     *
     * @param incident
     *            이번 통지를 적기 전의 사고
     * @param channel
     *            경로의 이름
     * @param breachWording
     *            이번 통지가 개인정보가 유출됐다고 알리는 글인지({@link PrivacyIncidents.NoticeRecord#breachWording})
     * @param recipients
     *            이번에 받는 사람. 한 사람에 값 하나다(회원 id, 이메일 주소)
     * @param received
     *            통지의 id들 → 그 가운데 하나라도 받은 사람. {@code recipients}와 같은 값으로 가리킨다
     * @param <K>
     *            사람을 가리키는 값
     */
    public static <K> NoticePeople count(PrivacyIncident incident, String channel, boolean breachWording,
            Collection<K> recipients, Function<List<Long>, Set<K>> received) {
        List<Notice> earlier = incident.notices()
                .stream()
                .filter(notice -> channel.equals(notice.channel()))
                .toList();
        int first = newcomers(recipients, received.apply(ids(earlier)));
        int breach = breachWording
                ? newcomers(recipients, received.apply(ids(earlier.stream()
                        .filter(Notice::breachWording)
                        .toList())))
                : 0;
        return new NoticePeople(first, breach);
    }

    private static <K> int newcomers(Collection<K> recipients, Set<K> before) {
        Set<K> people = new HashSet<>(recipients);
        people.removeAll(before);
        return people.size();
    }

    private static List<Long> ids(List<Notice> notices) {
        return notices.stream()
                .map(Notice::id)
                .toList();
    }
}
