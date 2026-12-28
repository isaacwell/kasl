package org.example.demo.examplepost;

import dev.isaacwell.kasl.i18n.KstTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 행사 날짜와 장소를 이름과 함께 적은 글("행사 날짜: …", "장소: …"). 첫 HTML과 RSS 요약이 함께 쓴다. 화면은 프론트의 {@code ExamplePostEvent}가 그린다.
 */
@Component
class ExamplePostEventTexts {

    private final MessageSource messages;

    ExamplePostEventTexts(MessageSource messages) {
        this.messages = messages;
    }

    /** 날짜 한 줄과 장소 한 줄. 종료일이 없거나 시작일과 같으면 날짜를 하나만 적는다. */
    List<String> lines(LocalDate startsOn, @Nullable LocalDate endsOn, String venue, Locale locale) {
        String start = KstTime.formatDate(startsOn, locale);
        String dates = endsOn == null || endsOn.equals(startsOn)
                ? start
                : message("site.example-post.event.period", locale, start, KstTime.formatDate(endsOn, locale));
        return List.of(message("site.example-post.event.dates", locale, dates),
                message("site.example-post.event.venue", locale, venue));
    }

    private String message(String key, Locale locale, Object... args) {
        String text = messages.getMessage(key, args, key, locale);
        return text == null ? "" : text;
    }
}
