package org.example.demo.estimatesheet;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.example.demo.estimatesheet.EstimateSheetController.EstimateSheetRequest;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 견적 요청서의 내용(글 파일)을 만든다. 문구는 요청한 화면의 언어로 적는다.
 */
@Component
class EstimateSheets {

    private static final String KEY = "site.estimate-sheet.";

    private final MessageSource messages;

    EstimateSheets(MessageSource messages) {
        this.messages = messages;
    }

    String fileName(Locale locale) {
        return text("file-name", locale) + ".txt";
    }

    byte[] write(EstimateSheetRequest request, Locale locale) {
        StringBuilder sheet = new StringBuilder(text("title", locale)).append("\r\n\r\n");
        line(sheet, "project", request.project()
                .strip(), locale);
        line(sheet, "work", text("work." + request.work()
                .name()
                .toLowerCase(Locale.ROOT)
                .replace('_', '-'), locale), locale);
        String details = request.details();
        line(sheet, "details", details == null || details.isBlank() ? text("none", locale) : details.strip(), locale);
        return sheet.toString()
                .getBytes(StandardCharsets.UTF_8);
    }

    private void line(StringBuilder sheet, String label, String value, Locale locale) {
        sheet.append(text(label, locale))
                .append(": ")
                .append(value)
                .append("\r\n");
    }

    private String text(String key, Locale locale) {
        return messages.getMessage(KEY + key, null, locale);
    }
}
