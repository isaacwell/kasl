package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.privacy.PrivacyIncident.Notice;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;

/**
 * 한 사고의 통지를 모아 센 사람 수. 같은 이메일 경로에서 여러 번 받은 사람은 한 번만 센다. 다른 경로와 직접 알림에서 같은 사람이 겹쳤는지는 기록만으로 알 수 없으므로 가장 적은 수와 가장 많은 수를 함께
 * 준다. 홈페이지 게시는 몇 명이 보았는지 알 수 없어 세지 않는다.
 *
 * @param leastPeople
 *            통지한 사람의 가장 적은 수: 경로마다 센 사람 수와 직접 알림에 적은 수 가운데 가장 큰 것(모두 겹쳤을 때)
 * @param mostPeople
 *            통지한 사람의 가장 많은 수: 경로마다 센 사람 수와 직접 알림에 적은 수를 모두 더한 것(하나도 겹치지 않았을 때)
 * @param subjects
 *            보호위원회 신고 대상인지 판단할 때 쓰는, 유출된 정보주체 수(시행령 제40조 ① 1호). 관리자가 적은 수가 {@code leastSubjects}보다 적지 않으면 그 수다. 적지 않았거나
 *            그보다 적으면 {@code mostSubjects}다: 겹쳤는지 모르면 많은 쪽으로 보아 신고 대상을 놓치지 않는다
 * @param leastSubjects
 *            개인정보가 유출됐다는 글(유출 통지, 유출됐다고 적은 추가 통지)을 받은 사람의 가장 적은 수. 유출 가능성이나 유출되지 않음만 알린 사람은 유출된 사람이 아니므로 넣지 않는다
 * @param mostSubjects
 *            기록으로 볼 때 가장 많은 유출된 정보주체 수: 유출됐다는 글을 받은 사람을 경로와 직접 알림마다 모두 더하고, 연락처를 몰라 보내지 못한 수를 더한 것. 추가 통지는 앞서 알린 사람에게
 *            다시 보내는 것이 보통이라, 그 통지의 모르는 수는 유출 통지들의 합보다 클 때만 쓴다
 * @param awaitingResult
 *            유출 가능성을 이메일로 알린 뒤 유출 통지도 유출되지 않음 통지도 이메일로 받지 못한 사람 가운데, 지금도 정보가 남아 있어 이메일로 알릴 수 있는 사람 수. 종결한 사고는 세지 않고 0이다
 * @param possibilityOutsideMail
 *            유출 가능성을 직접 알림이나 게시로 알린 기록이 있는지. 그 사람들이 결과를 받았는지는 셀 수 없다
 * @param resultOutsideMail
 *            유출 통지나 유출되지 않음 통지를 직접 알림이나 게시로 한 기록이 있는지. 누가 받았는지는 셀 수 없다
 */
@ModuleApi
public record NoticeTally(int leastPeople, int mostPeople, int subjects, int leastSubjects, int mostSubjects,
        int awaitingResult, boolean possibilityOutsideMail, boolean resultOutsideMail) {

    /**
     * 통지 기록으로 센다.
     *
     * @param estimate
     *            관리자가 적은 정보주체 수. 적지 않았으면 {@code null}
     * @param notices
     *            사고의 통지
     * @param awaiting
     *            경로가 지금 찾은, 결과를 이메일로 받지 못한 사람 수
     */
    public static NoticeTally of(@Nullable Integer estimate, List<Notice> notices, int awaiting) {
        Count noticed = new Count();
        Count breached = new Count();
        Map<String, Integer> missedByBreach = new HashMap<>();
        Map<String, Integer> missedByFollowUp = new HashMap<>();
        boolean possibility = false;
        boolean result = false;
        for (Notice notice : notices) {
            NoticePeople people = notice.people();
            boolean breach = notice.breachWording();
            if (people != null) {
                noticed.mail(notice.channel(), people.firstNoticed());
                breached.mail(notice.channel(), people.firstBreachNoticed());
            } else {
                possibility = possibility || notice.kind() == NoticeKind.POSSIBILITY;
                result = result || notice.kind()
                        .result();
                Integer count = notice.recipientCount();
                if (count != null) {
                    noticed.manual(count);
                    if (breach) {
                        breached.manual(count);
                    }
                }
            }
            Integer missed = notice.unknownContactCount();
            if (breach && missed != null) {
                if (notice.kind() == NoticeKind.FOLLOW_UP) {
                    missedByFollowUp.merge(notice.channel(), missed, Math::max);
                } else {
                    missedByBreach.merge(notice.channel(), missed, Integer::sum);
                }
            }
        }
        missedByFollowUp.forEach((channel, missed) -> missedByBreach.merge(channel, missed, Math::max));
        int unknown = missedByBreach.values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum();
        int least = breached.least();
        int most = breached.most() + unknown;
        return new NoticeTally(noticed.least(), noticed.most(), estimate != null && estimate >= least
                ? estimate
                : most, least, most, awaiting, possibility, result);
    }

    /** 사람 수. 이메일은 경로마다 더하고, 경로끼리와 직접 알림은 겹쳤는지 모른다. */
    private static final class Count {

        private final Map<String, Integer> byChannel = new HashMap<>();

        private int largestManual;

        private int allManual;

        void mail(String channel, int people) {
            byChannel.merge(channel, people, Integer::sum);
        }

        void manual(int people) {
            largestManual = Math.max(largestManual, people);
            allManual += people;
        }

        int least() {
            return Math.max(largestManual, byChannel.values()
                    .stream()
                    .mapToInt(Integer::intValue)
                    .max()
                    .orElse(0));
        }

        int most() {
            return allManual + byChannel.values()
                    .stream()
                    .mapToInt(Integer::intValue)
                    .sum();
        }
    }

    /** 유출 가능성을 알린 사람 가운데 결과를 알리지 않은 사람이 남은 것이 기록으로 확실한지. 직접 알림이나 게시로 결과를 알렸으면 관리자가 종결할 때 확인한다. */
    boolean resultMissing() {
        return awaitingResult > 0 && !resultOutsideMail;
    }

    /** 유출 가능성을 알린 사람 모두에게 결과를 알렸는지 기록만으로는 알 수 없어, 종결할 때 관리자가 확인해야 하는지. */
    boolean resultUnconfirmed() {
        return awaitingResult > 0 || possibilityOutsideMail;
    }
}
