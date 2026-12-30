package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.SiteQuestion.Choice;
import dev.isaacwell.kasl.newsite.SiteQuestion.Document;
import dev.isaacwell.kasl.newsite.SiteQuestion.Input;
import dev.isaacwell.kasl.newsite.SiteQuestion.Paragraph;
import dev.isaacwell.kasl.newsite.SiteQuestion.ReasonExample;
import dev.isaacwell.kasl.newsite.SiteQuestion.Section;
import dev.isaacwell.kasl.newsite.SiteQuestion.SkipRule;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 명령줄용 질문({@link SiteQuestions#prompts})을 명령줄의 글로 만든다: 물을 때의 화면, 빠진 답의 안내, 답변 파일 견본. 명령줄에만 맞는 말(Enter, {@code --yes},
 * "이 PC")은 이곳에서만 붙인다.
 */
final class QuestionText {

    private static final String INDENT = "  ";

    private static final String LOCAL_RANDOM = "무작위 값은 이 PC에서 만듭니다.";

    private static final String SUGGESTED = ". 대화형에서 비워 두면 KASL이 제안하는 글을 사용합니다";

    /** 설명 끝에 더하는, 명령줄에서 답하는 방법. */
    private static final Map<String, String> NOTES = Map.of(SiteQuestions.ADMIN_PATH, LOCAL_RANDOM,
            SiteQuestions.ADMIN_USERNAME, LOCAL_RANDOM, SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS,
            "지금 정하지 않으려면 대화형은 빈 답(Enter), 묻지 않는 실행(--yes)은 " + SiteQuestions.LATER + "를 줍니다.");

    /** 받는 값의 줄에 더하는 글. */
    private static final Map<String, String> VALUE_NOTES = Map.of(SiteQuestions.LEGAL_RECORDS_RETENTION_REASON,
            SUGGESTED, SiteQuestions.LEGAL_REVIEW_RECORDS_RETENTION_REASON,
            ". " + SiteQuestions.RECOMMENDED_RECORD_YEARS + "년이면 대화형에서 비워 둘 때 KASL이 제안하는 글을 사용합니다");

    private static final String SALES_CONDITION = SiteQuestions.LEGAL_SALES_KINDS + "가 " + SiteQuestions.NONE
            + "이면 주지 않습니다";

    /** 답변 파일 견본에 적는, 앞의 답에 따라 받는 값이 좁아지는 질문의 조건({@link SkipRule}, {@link SiteQuestions#resolve}의 검사와 같다). */
    static final Map<String, String> TEMPLATE_CONDITIONS = Map.of(SiteQuestions.LEGAL_SALES_BUYERS, SALES_CONDITION,
            SiteQuestions.LEGAL_SALES_RECURRING, SALES_CONDITION, SiteQuestions.LEGAL_SALES_HOSTING_PROVIDER,
            SALES_CONDITION, SiteQuestions.LEGAL_PREVENTIVE_MEASURE,
            SiteQuestions.LEGAL_TELECOM_BUSINESS + "가 no면 no만 됩니다(비워 두면 no로 정해집니다)",
            SiteQuestions.LEGAL_ACCESS_LOG_KEEP_DAYS,
            SiteQuestions.LEGAL_TELECOM_BUSINESS + "가 yes면 " + SiteQuestions.ACCESS_LOG_LEGAL_DAYS + "만 됩니다(비워 두면 "
                    + SiteQuestions.ACCESS_LOG_LEGAL_DAYS + "으로 정해집니다)",
            SiteQuestions.LEGAL_BACKUP_RETENTION_DAYS,
            SiteQuestions.INFRA + "=" + SiteQuestions.INFRA_RECOMMENDED + "면 " + SiteQuestions.RECOMMENDED_BACKUP_DAYS
                    + "만 됩니다(비워 두면 " + SiteQuestions.RECOMMENDED_BACKUP_DAYS + "으로 정해집니다)",
            SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS,
            SiteQuestions.LEGAL_RECORDS_RETENTION_YEARS + "(년) × 12 이하여야 합니다. 신고 모듈을 사용하지 않아 지금 정하지 않으면 "
                    + SiteQuestions.LATER,
            SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_REASON,
            SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS + "가 " + SiteQuestions.LATER + "면 주지 않습니다");

    private QuestionText() {
    }

    /** 질문을 물을 때 보이는 글: 제목, 설명, 받는 값. 화면 너비에 맞춰 나눴다. */
    static String help(SiteQuestion question) {
        List<String> lines = new ArrayList<>();
        addTitle(lines, question);
        if (question.notice() != null) {
            addSection(lines, question.notice());
        }
        boolean described = false;
        for (Section section : question.sections()) {
            if (section.kind() == Section.Kind.EFFECT && !described) {
                addDescriptions(lines, question);
                described = true;
            }
            addSection(lines, section);
        }
        if (!described) {
            addDescriptions(lines, question);
        }
        for (ReasonExample example : question.reasonExamples()) {
            lines.add(INDENT + "예시(" + example.months() + "개월 이상일 때): " + example.reason());
        }
        Document document = question.document();
        if (document != null) {
            lines.add(INDENT + "자세한 설명: KASL 문서 " + document.path() + "의 \"" + document.heading() + "\"");
        }
        String note = NOTES.get(question.name());
        if (note != null) {
            lines.add(INDENT + note);
        }
        lines.add(INDENT + values(question));
        return fold(lines);
    }

    /** 빠진 답을 알릴 때의 요약: 제목과 받는 값. 설명이 한두 줄뿐인 질문은 설명도 넣는다. */
    static String brief(SiteQuestion question) {
        List<String> lines = new ArrayList<>();
        addTitle(lines, question);
        if (question.label() == null && question.sections()
                .stream()
                .allMatch(section -> section.heading() == null)) {
            for (Section section : question.sections()) {
                addSection(lines, section);
            }
        }
        lines.add(INDENT + values(question));
        return String.join("\n", lines);
    }

    /** 문단마다 화면 너비에 맞춰 나눈다. 한꺼번에 나누면 {@link GuideText#fold}가 다음 문단을 앞 문단에 이을 수 있다. */
    private static String fold(List<String> lines) {
        return String.join("\n", lines.stream()
                .map(GuideText::fold)
                .toList());
    }

    /** 제목. 짧은 글은 제목 뒤의 괄호에 넣고, 문장이면 바로 아래 줄에 둔다. */
    private static void addTitle(List<String> lines, SiteQuestion question) {
        lines.add(title(question));
        if (isSentence(question.hint())) {
            lines.add(INDENT + question.hint());
        }
    }

    private static boolean isSentence(@Nullable String hint) {
        return hint != null && hint.endsWith(".");
    }

    private static String title(SiteQuestion question) {
        StringBuilder title = new StringBuilder();
        if (question.label() != null) {
            title.append('[')
                    .append(question.label())
                    .append("] ");
        }
        title.append(question.title());
        List<String> notes = new ArrayList<>();
        if (question.hint() != null && !isSentence(question.hint())) {
            notes.add(question.hint());
        }
        SkipRule skip = question.skipRule();
        if (skip != null && skip.condition() != null) {
            notes.add(skip.condition());
        }
        if (!notes.isEmpty()) {
            title.append(" (")
                    .append(String.join(". ", notes))
                    .append(')');
        }
        return title.toString();
    }

    private static void addSection(List<String> lines, Section section) {
        String heading = section.heading();
        boolean first = true;
        if (heading != null) {
            // 물음으로 된 제목에는 쌍점을 붙이지 않는다
            heading = INDENT + heading + (heading.indexOf('?') < 0 ? ":" : "");
        }
        for (Paragraph paragraph : section.paragraphs()) {
            if (first && heading != null) {
                if (paragraph.depth() == 0) {
                    lines.add(heading + " " + paragraph.text());
                    first = false;
                    continue;
                }
                lines.add(heading);
            }
            first = false;
            lines.add(INDENT + INDENT.repeat(paragraph.depth()) + paragraph.text());
        }
    }

    private static void addDescriptions(List<String> lines, SiteQuestion question) {
        for (Choice choice : question.input()
                .choices()) {
            if (choice.description() != null) {
                lines.add(INDENT + choice.value() + ": " + choice.description());
            }
        }
    }

    private static String values(SiteQuestion question) {
        String values = switch (question.input()) {
            case Input.Text text -> text.format();
            case Input.Amount number -> {
                List<String> parts = new ArrayList<>();
                parts.add(number.min() + "~" + number.max() + "의 정수(" + number.unit() + ")");
                parts.addAll(shown(number.choices()));
                yield String.join(" | ", parts);
            }
            case Input.Choose choose when choose.multiple() -> {
                List<Choice> alone = choose.choices()
                        .stream()
                        .filter(Choice::exclusive)
                        .toList();
                List<Choice> several = choose.choices()
                        .stream()
                        .filter(choice -> !choice.exclusive())
                        .toList();
                yield String.join(" | ", shown(alone)) + " 또는 " + String.join(", ", shown(several))
                        + " 가운데 해당하는 것을 쉼표로 이어서";
            }
            case Input.Choose choose -> String.join(" | ", shown(choose.choices()));
        };
        return "값: " + values + VALUE_NOTES.getOrDefault(question.name(), "");
    }

    private static List<String> shown(List<Choice> choices) {
        return choices.stream()
                // yes와 no는 그대로 읽히므로 이름을 붙이지 않는다
                .map(choice -> SiteQuestions.YES_NO.contains(choice.value())
                        ? choice.value()
                        : choice.value() + "(" + choice.label() + ")")
                .toList();
    }

    /**
     * 묻지 않는 실행({@code --yes})이나 대화형의 입력이 먼저 끝났을 때 빠진 값을 한 번에 알리는 글: 질문마다 이름, 제목과 받는 값({@link #brief}), 그 뒤에 그대로 붙여 쓸
     * {@code --set} 예와 모든 질문의 설명을 받는 방법.
     */
    static String missing(List<SiteQuestion> missing, boolean interactive) {
        StringBuilder text = new StringBuilder(
                (interactive ? "입력이 끝나 답하지 않은 값 " : "묻지 않는 실행(--yes)에 꼭 줄 값 ") + missing.size() + "개가 없습니다");
        List<String> sets = new ArrayList<>();
        for (SiteQuestion question : missing) {
            text.append("\n\n")
                    .append(question.name())
                    .append(": ")
                    .append(brief(question));
            sets.add("--set " + question.name() + "=<값>");
        }
        text.append("\n\n예: ")
                .append(String.join(" ", sets))
                .append(interactive ? "\n" : "\n질문마다의 자세한 설명은 --yes 없이 실행하면(대화형) 표시되고, ")
                .append("모든 질문의 설명·값·기본값을 답변 파일 샘플로 받으려면 ")
                .append(NewSiteCli.ANSWERS_TEMPLATE)
                .append(" <파일>(채운 뒤 --answers <파일>)");
        return text.toString();
    }

    /** 답변 파일 견본({@link SiteQuestions#answersTemplate}). */
    static String answersTemplate() {
        StringBuilder text = new StringBuilder();
        text.append("# 새 사이트 생성기의 답변 파일 샘플 (UTF-8, 한 줄에 이름=값. #으로 시작하는 줄과 빈 줄은 읽지 않습니다)\n")
                .append("# 사용법: 줄 맨 앞의 #을 삭제하고 값을 채운 뒤 --answers <이 파일> --yes로 만듭니다. #으로 남긴 값은 기본값을 사용합니다.\n")
                .append("# (필수)가 붙은 값은 기본값이 없어 꼭 채웁니다. 관리자 주소와 첫 관리자 아이디는 비워 두면 이 PC에서 무작위로 만듭니다.\n")
                .append("# ")
                .append(SiteQuestions.PACKAGE_NAME)
                .append(": 묻지 않습니다. 본 사이트 도메인의 역순으로 만듭니다(예: myorg.or.kr → kr.or.myorg). 변경하려면 ")
                .append(SiteQuestions.PACKAGE_NAME)
                .append("=… 줄을 추가합니다.\n");
        for (SiteQuestion question : SiteQuestions.prompts()) {
            // 꼭 답하는 값은 제안을 채우지 않는다: 권장값은 설명에만 둔다
            String fallback = question.required()
                    ? null
                    : question.defaultValue(Map.of(SiteQuestions.SITE_CODE, "<" + SiteQuestions.SITE_CODE + ">",
                            SiteQuestions.SITE_DOMAIN, "<" + SiteQuestions.SITE_DOMAIN + ">"));
            text.append("\n# ---- ")
                    .append(question.name())
                    .append(requiredMark(question))
                    .append(" ----\n");
            String condition = TEMPLATE_CONDITIONS.get(question.name());
            if (condition != null) {
                text.append("# 조건: ")
                        .append(condition)
                        .append('\n');
            }
            if (fallback != null) {
                text.append("# 기본값: ")
                        .append(fallback)
                        .append('\n');
            }
            for (String line : help(question).lines()
                    .toList()) {
                text.append("# ")
                        .append(line)
                        .append('\n');
            }
            text.append('#')
                    .append(question.name())
                    .append('=')
                    .append(fallback == null || fallback.contains("<") ? "" : fallback)
                    .append('\n');
        }
        return text.toString();
    }

    private static String requiredMark(SiteQuestion question) {
        if (!question.required()) {
            return "";
        }
        SkipRule skip = question.skipRule();
        String when = skip == null ? null : requiredWhen(skip);
        return when == null ? " (필수)" : " (" + when + " 필수)";
    }

    /** 건너뛰는 규칙이 있는 질문이 필수인 때. */
    private static @Nullable String requiredWhen(SkipRule skip) {
        return switch (skip.question()) {
            case SiteQuestions.INFRA -> SiteQuestions.INFRA + "=" + SiteQuestions.INFRA_NONE + "이면";
            case SiteQuestions.LEGAL_TELECOM_BUSINESS ->
                skip.question() + "가 " + (skip.answer()
                        .equals("no") ? "yes" : "no") + "면";
            case SiteQuestions.LEGAL_SALES_KINDS -> skip.question() + "가 " + skip.answer() + "이 아니면";
            case SiteQuestions.LEGAL_REQUEST_DOCUMENTS_RETENTION_MONTHS ->
                skip.question() + "가 " + skip.answer() + "가 아니면";
            default -> null;
        };
    }
}
