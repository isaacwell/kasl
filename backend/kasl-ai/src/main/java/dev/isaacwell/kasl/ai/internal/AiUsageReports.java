package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiKeyScope;
import dev.isaacwell.kasl.ai.AiProfile;
import dev.isaacwell.kasl.ai.AiTask;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiEventView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiQuotaView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiTaskUsageView;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiUsageView;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.MessageSource;

/**
 * 월 사용량: 요청 수와 토큰 수. 금액은 세지 않는다: 금액 한도와 알림은 공급자 쪽(키별 프로젝트·작업 공간)에서 본다.
 */
public class AiUsageReports {

    /** 공급자의 한도 거절을 "지금 멈춘 키"로 보는 기간. 그 뒤로 그 키의 성공이 있으면 풀린 것으로 본다. */
    static final Duration QUOTA_WINDOW = Duration.ofDays(1);

    private final AiUsageRepository usage;

    private final Map<String, String> labelKeys = new HashMap<>();

    private final MessageSource messages;

    private final Clock clock;

    public AiUsageReports(AiUsageRepository usage, List<AiTask> tasks, MessageSource messages, Clock clock) {
        this.usage = usage;
        for (AiTask task : tasks) {
            labelKeys.put(task.key(), task.labelKey());
        }
        labelKeys.put(AiProfile.ADMIN_ASSISTANT.key(), "kasl.ai.task.admin-assistant");
        labelKeys.put(AiProfile.VISITOR_ASSISTANT.key(), "kasl.ai.task.visitor-assistant");
        this.messages = messages;
        this.clock = clock;
    }

    /** 이번 달(한국 시간). */
    public YearMonth currentMonth() {
        return YearMonth.from(KstTime.today(clock));
    }

    /** 그 달의 사용량. */
    public AiUsageView month(YearMonth month) {
        List<AiTaskUsageView> tasks = new ArrayList<>();
        long requests = 0;
        long inputTokens = 0;
        long outputTokens = 0;
        for (AiUsageRepository.TaskUsage row : usage.byTask(month)) {
            tasks.add(new AiTaskUsageView(row.task(), label(row.task()), row.requests(), row.failures(), row
                    .inputTokens(), row.outputTokens()));
            requests += row.requests();
            inputTokens += row.inputTokens();
            outputTokens += row.outputTokens();
        }
        return new AiUsageView(month.toString(), requests, inputTokens, outputTokens, tasks, usage.events(month)
                .stream()
                .map(event -> new AiEventView(event.profile(), event.event(), event.hits()))
                .toList(), quota());
    }

    /** 공급자의 사용 한도에 닿아 지금 멈춘 키(최근 하루 안의 마지막 결과가 한도 거절인 키). */
    public List<AiQuotaView> quota() {
        Instant since = clock.instant()
                .minus(QUOTA_WINDOW);
        List<AiQuotaView> reached = new ArrayList<>();
        for (AiKeyScope scope : List.of(AiKeyScope.ADMIN, AiKeyScope.VISITOR)) {
            Optional<Instant> at = usage.quotaReachedSince(scope, since);
            at.ifPresent(instant -> reached.add(new AiQuotaView(scope.name(), instant)));
        }
        return reached;
    }

    /** 작업의 화면 이름. */
    public String label(String task) {
        String key = labelKeys.get(task);
        if (key == null) {
            return task;
        }
        String label = messages.getMessage(key, null, task, KaslLocales.ADMIN_LOCALE);
        return label == null ? task : label;
    }
}
