package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 감사 기록의 상세 값에 이름({@code name()})으로 남는 enum의 상수마다 화면에 보일 이름({@code kasl.audit.value.….<항목>.<상수>})이 사전에 있는지 본다. 없으면 감사
 * 로그의 [자세히]에 {@code COURT_ORDER} 같은 코드가 그대로 보인다. 상수를 더하면 이름도 더해야 통과한다.
 */
class AuditCodeValueNamesTest {

    /** 작업, 상세 값의 이름, enum이 있는 파일, enum의 이름, 그 작업에 남지 않는 상수. */
    private static final String CODED = """
            access.rule.add|kind|IpRuleKind|IpRuleKind|
            access.rule.remove|kind|IpRuleKind|IpRuleKind|
            access.rule.add|scope|IpRuleScope|IpRuleScope|
            access.blocked|area|IpRuleScope|IpRuleScope|
            access.blocked|verdict|IpAccessVerdict|IpAccessVerdict|ALLOWED
            privacy.request.register|channel|PrivacyRequest|Channel|
            privacy.request.register|kinds|PrivacyRequest|Kind|
            privacy.request.receive-online|kinds|PrivacyRequest|Kind|
            privacy.request.update|relation|PrivacyRequest|Relation|
            privacy.request.register|representative_proof|PrivacyRequest|RepresentativeProof|
            privacy.request.decide|outcome|PrivacyRequest|Outcome|
            privacy.request.decide|refusal_basis|PrivacyRequest|RefusalBasis|
            privacy.request.close-unverified|reason|PrivacyRequest|UnverifiedReason|
            privacy.request.close-unverified|verification_requests|PrivacyRequest|ContactChannel|
            privacy.request.content-erase|choice|PrivacyRequest|WithdrawnChoice|
            privacy.request.decide|withdrawn_choice|PrivacyRequest|WithdrawnChoice|
            privacy.request.content-erase|result|PrivacyRequest|ContentResult|
            privacy.request.decide|contents|PrivacyRequest|ContentResult|
            privacy.incident.open|kind|PrivacyIncident|IncidentKind|
            privacy.incident.open|groups|PrivacyIncident|Group|
            privacy.incident.close|groups_without_mail_notice|PrivacyIncident|Group|
            privacy.incident.open|sensitive_or_unique|PrivacyIncident|Answer|
            privacy.incident.open|external_intrusion|PrivacyIncident|Answer|
            privacy.incident.report|report_status|PrivacyIncident|ReportStatus|
            privacy.incident.intrusion-report|intrusion_report_status|PrivacyIncident|IntrusionReportStatus|
            privacy.incident.notice|kind|PrivacyIncident|NoticeKind|
            privacy.incident.notice-draft.start|kind|PrivacyIncident|NoticeKind|
            privacy.incident.notice|purpose|PrivacyIncident|NoticePurpose|
            privacy.incident.notice-draft.start|purpose|PrivacyIncident|NoticePurpose|
            privacy.incident.notice|variant|PrivacyIncident|Group|
            privacy.incident.notice.test-send|variant|PrivacyIncident|Group|
            privacy.incident.notice-draft.save|languages|IncidentNoticeDraft|LanguageChoice|
            privacy.incident.notice-draft.save|blocks_edited|PrivacyIncident|Group|
            privacy.provision.register|use_type|PrivacyProvision|UseType|
            privacy.provision.register|status|PrivacyProvision|ProvisionStatus|
            privacy.provision.register|request_type|PrivacyProvision|RequestType|
            privacy.provision.register|basis_article|BasisArticle|BasisArticle|
            privacy.provision.register|access_visibility|PrivacyProvision|Visibility|
            privacy.provision.subjects|method|PrivacyProvision|ScopeMethod|
            privacy.recipient.register|basis_article|BasisArticle|BasisArticle|
            privacy.recipient.register|consent_source|ProvisionRecipient|ConsentSource|
            privacy.recipient.register|delivery|ProvisionRecipient|Delivery|
            privacy.recipient.register|access_visibility|PrivacyProvision|Visibility|
            retention.hold.register|basis|RetentionHoldBasis|RetentionHoldBasis|
            retention.hold.register|reason_type|RetentionHoldReasonType|RetentionHoldReasonType|
            retention.hold.register|consent_items|RetentionConsentItem|RetentionConsentItem|
            retention.hold.register|disclosure|RetentionDisclosure|RetentionDisclosure|
            retention.hold.register|consent_notice|RetentionConsentNotice|RetentionConsentNotice|
            policy.draft.create|kind|PolicyKind|PolicyKind|
            policy.internal-plan.omit|entity|InternalPlanOmissionGround|InternalPlanOmissionGround|
            review.export|kinds|ReviewExportKind|ReviewExportKind|
            review.purge|kind|ReviewRecordKind|ReviewRecordKind|
            form.submission.status|from|FormSubmissionStatus|FormSubmissionStatus|
            form.submission.status|to|FormSubmissionStatus|FormSubmissionStatus|
            content.publish|from|PublishStatus|PublishStatus|
            content.unpublish|to|PublishStatus|PublishStatus|
            site.ai-crawlers.confirm|policy|AiCrawlerPolicy|AiCrawlerPolicy|
            legal-request.event|action|LegalRequests|LegalAction|CLAIMANT_NOTIFIED,COPY_SENT,NOTICE_DONE,RESUME_REQUESTED,RESUME_DECISION,SUIT_FILED
            comment.thread.close|mode|CommentClosedMode|CommentClosedMode|OPEN
            comment.thread.open|previousMode|CommentClosedMode|CommentClosedMode|OPEN
            member.breach-notice.send|kind|PrivacyIncident|NoticeKind|
            member.breach-notice.send|scope|MemberIncidentChannel|MemberNoticeScope|
            member.usage-notice.refuse|method|MemberUsageNoticeRefusalMethod|MemberUsageNoticeRefusalMethod|
            ai.task.blocked|kinds|PersonalDataKind|PersonalDataKind|
            ai.task.run|key|AiKeyScope|AiKeyScope|
            ai.task.run|stop|AiStopReason|AiStopReason|
            ai.task.run|stop|AiProviderException|Kind|
            ai.assistant.tool|risk|AiToolRisk|AiToolRisk|
            """;

    /**
     * 이메일의 종류를 변수로 넘기는 발송 호출: 파일, 넘기는 식, 그 자리에 오는 종류. {@code subject:<앞부분>}은 사전에 제목({@code <앞부분><이름>.subject})이 있는 이름
     * 전부이고, {@code source:<정규식>}은 그 파일의 소스에서 찾은 첫 묶음 전부다. {@code -}는 받은 종류를 그대로 넘기기만 하는 곳이다(부르는 쪽을 따로 본다).
     */
    private static final String FORWARDED_KINDS = """
            AdminMails|"admin." + name|admin.|subject:kasl.mail.auth.
            MemberMails|"member." + name|member.|source:(?<=terminationNotice\\(|approved \\? |"approved" : )"([a-z-]+)"
            MemberMails|"member.security." + name|member.security.|subject:kasl.member.mail.security.
            OpsAlerts|"ops." + kind||-
            RepeatedOpsAlerts|kind||-
            MailTestSends|kind||-
            IncidentNoticeMail|outboxKind||-
            IncidentNoticeDrafts|outboxKind||-
            MasterKeyRekeying|kind|ops.|source:_KIND = "(master-key-[a-z-]+)"
            KrIpListAlerts|kind|ops.|source:, "(kr-ip-[a-z-]+)"
            SubscriptionMails|"commerce.subscription." + kind|commerce.subscription.|source:return send\\("([a-z-]+)"
            WithdrawalMails|kind|commerce.|source:(?<![\\w.])send\\("commerce\\.([a-z-]+)"
            AllowOnlyAlerts|kind|ops.|source:_KIND = "(ip-allow-only-[a-z-]+)"
            HostJobAlerts|kind|ops.host-job-|source:(?:new Watched\\(|public static final String [A-Z_]+ = )"([a-z-]+)"
            """;

    /** 이메일을 보내는 호출. 받는 쪽의 이름과 메소드로 종류가 몇째 인자인지 정한다. */
    private static final Pattern MAIL_CALL = Pattern.compile(
            "(\\w+)(?:\\(\\))?\\s*\\.(enqueue|enqueueInBatch|sendLink|send|sendIfDue|sendIfDueOrNew)\\(");

    /** 글자로 된 상수({@code String KIND = "form.reply"}). */
    private static final Pattern TEXT_CONSTANT = Pattern.compile("\\bString ([A-Z][A-Z_]*)\\s*=\\s*\"([^\"]+)\"");

    /** 발송 호출에 넘긴 이메일 종류의 식. 운영 알림이면 앞에 {@code ops:}를 붙인다. */
    static List<String> mailKindArguments(String source) {
        String code = source.replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)^\\s*//.*$", "");
        List<String> found = new ArrayList<>();
        Matcher call = MAIL_CALL.matcher(code);
        while (call.find()) {
            String receiver = call.group(1);
            String method = call.group(2);
            boolean ops = method.startsWith("sendIfDue") || (method.equals("send") && receiver.matches(
                    "(?i).*alerts"));
            boolean test = method.equals("send") && receiver.equals("testSends");
            if ((method.equals("send") && !ops && !test) || receiver.endsWith("Jobs")) {
                continue;
            }
            List<String> arguments = arguments(code, call.end());
            int index = method.startsWith("sendIfDue") ? 2 : test || method.equals("enqueueInBatch") ? 1 : 0;
            // 유출 통지의 묶음 발송은 묶음 번호를 먼저 받는다: mail.enqueue(batchId, kind, message)
            if (method.equals("enqueue") && arguments.getFirst()
                    .toLowerCase(Locale.ROOT)
                    .endsWith("batchid")) {
                index = 1;
            }
            found.add((ops ? "ops:" : "") + arguments.get(index));
        }
        return found;
    }

    /** 여는 괄호 다음부터 그 호출의 인자를 쉼표로 나눈다. */
    private static List<String> arguments(String code, int start) {
        List<String> arguments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        int depth = 0;
        for (int i = start; i < code.length(); i++) {
            char c = code.charAt(i);
            quoted ^= c == '"' && code.charAt(i - 1) != '\\';
            if (!quoted && depth == 0 && (c == ',' || c == ')')) {
                arguments.add(current.toString()
                        .strip());
                current.setLength(0);
                if (c == ')') {
                    break;
                }
                continue;
            }
            if (!quoted) {
                depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            }
            current.append(c);
        }
        return arguments;
    }

    /** 소스에서 enum의 상수를 모은다. 주석과 생성자의 인자는 넘긴다. */
    static Set<String> constants(String source, String name) {
        String code = source.replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\n]*", "");
        Matcher head = Pattern.compile("\\benum " + name + "\\b[^{]*\\{")
                .matcher(code);
        Set<String> found = new TreeSet<>();
        if (!head.find()) {
            return found;
        }
        StringBuilder names = new StringBuilder();
        int depth = 0;
        for (int i = head.end(); i < code.length(); i++) {
            char c = code.charAt(i);
            if (depth == 0 && (c == ';' || c == '}')) {
                break;
            }
            depth += c == '(' ? 1 : 0;
            if (depth == 0) {
                names.append(c);
            }
            depth -= c == ')' ? 1 : 0;
        }
        for (String each : names.toString()
                .split(",", -1)) {
            if (!each.isBlank()) {
                found.add(each.strip());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("constants 테스트")
    class ConstantsTest {

        @Test
        @DisplayName("주석 안의 이름과 생성자의 인자는 넘기고 상수만 모은다")
        void constants_enumWithArguments_collectsNamesOnly() {
            // Given
            String source = """
                    public enum Kind {
                        /** 첫째, OLD */
                        FIRST(false, Other.VALUE),
                        SECOND_ONE(true); // 끝
                        Kind(boolean flag) {}
                    }
                    """;

            // When
            Set<String> constants = constants(source, "Kind");

            // Then
            assertThat(constants).containsExactly("FIRST", "SECOND_ONE");
        }
    }

    @Nested
    @DisplayName("mailKindArguments 테스트")
    class MailKindArgumentsTest {

        @Test
        @DisplayName("발송 호출마다 종류의 자리에 있는 식을 모으고, 메일이 아닌 호출과 주석은 넘긴다")
        void mailKindArguments_calls_collectsKindExpressions() {
            // Given
            String source = """
                    // outbox.enqueue("old", message);
                    outbox.enqueue("form.reply", composer.compose(address, locale, template));
                    outbox.sendLink("admin." + name, message, sent -> finish(link, sent));
                    outbox.enqueueInBatch(batchId, outboxKind, message);
                    testSends().send(admin, TEST_KIND, address -> compose(address));
                    opsAlerts.send(kind, template);
                    alerts.sendIfDue(Action.ALERT, "actor", ALERT_KIND, INTERVAL, SLACK, template, details);
                    purgeJobs.enqueue(leftover, true, false);
                    mailSender.send(mime);
                    """;

            // When
            List<String> kinds = mailKindArguments(source);

            // Then
            assertThat(kinds).containsExactly("\"form.reply\"", "\"admin.\" + name", "outboxKind", "TEST_KIND",
                    "ops:kind", "ops:ALERT_KIND");
        }
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("감사 기록에 코드로 남는 상수마다 그 작업에서 찾는 kasl.audit.value 이름이 있다")
        void repository_codedDetails_haveNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = TrackedFiles.list(root, "backend/*/src/main/java/*.java");
            Set<String> keys = new TreeSet<>();
            for (String file : TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties")) {
                Matcher matcher = Pattern.compile("(?m)^kasl\\.audit\\.value\\.([^=\\s]+)\\s*=")
                        .matcher(read(root.resolve(file)));
                while (matcher.find()) {
                    keys.add(matcher.group(1));
                }
            }

            // When
            Set<String> unread = new TreeSet<>();
            Set<String> unnamed = new TreeSet<>();
            for (String line : CODED.lines()
                    .toList()) {
                String[] row = line.split("\\|", -1);
                String file = sources.stream()
                        .filter(source -> source.endsWith("/" + row[2] + ".java"))
                        .findFirst()
                        .orElseThrow();
                Set<String> constants = constants(read(root.resolve(file)), row[3]);
                if (constants.isEmpty()) {
                    unread.add(row[2] + "." + row[3]);
                }
                constants.removeAll(List.of(row[4].split(",", -1)));
                for (String constant : constants) {
                    if (AuditDetailNamesTest.fieldKeys(row[0], row[1] + "." + constant)
                            .stream()
                            .noneMatch(keys::contains)) {
                        unnamed.add(row[0] + " " + row[1] + " " + constant);
                    }
                }
            }

            // Then
            assertThat(unread).as("상수를 읽지 못한 enum")
                    .isEmpty();
            assertThat(unnamed).as("감사 로그에 코드 그대로 보이는 값. 그 모듈의 사전에 kasl.audit.value.<작업>.<항목>.<상수>를 두세요")
                    .isEmpty();
        }

        @Test
        @DisplayName("발송하는 이메일의 종류마다 발송 실패 기록에 보일 kasl.audit.value.mail.kind 이름이 있다")
        void repository_mailKinds_haveNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> sources = TrackedFiles.list(root, "backend/*/src/main/java/*.java");
            StringBuilder dictionary = new StringBuilder();
            for (String file : TrackedFiles.list(root, "backend/*/src/main/resources/messages/*.properties")) {
                dictionary.append(read(root.resolve(file)))
                        .append('\n');
            }
            Map<String, List<String>> forwarded = new TreeMap<>();
            for (String line : FORWARDED_KINDS.lines()
                    .toList()) {
                String[] row = line.split("\\|", 4);
                List<String> kinds = new ArrayList<>();
                if (!row[3].equals("-")) {
                    boolean subject = row[3].startsWith("subject:");
                    String rule = row[3].substring(row[3].indexOf(':') + 1);
                    Matcher name = subject
                            ? Pattern.compile("(?m)^" + Pattern.quote(rule) + "([a-z0-9-]+)\\.subject\\s*=")
                                    .matcher(dictionary)
                            : Pattern.compile(rule)
                                    .matcher(read(root.resolve(sources.stream()
                                            .filter(source -> source.endsWith("/" + row[0] + ".java"))
                                            .findFirst()
                                            .orElseThrow())));
                    while (name.find()) {
                        kinds.add(row[2] + name.group(1));
                    }
                    assertThat(kinds).as(line)
                            .isNotEmpty();
                }
                forwarded.put(row[0] + "|" + row[1], kinds);
            }

            // When
            Set<String> kinds = new TreeSet<>();
            Set<String> unread = new TreeSet<>();
            Set<String> unused = new TreeSet<>(forwarded.keySet());
            for (String file : sources) {
                String source = read(root.resolve(file));
                String type = file.substring(file.lastIndexOf('/') + 1)
                        .replace(".java", "");
                Map<String, String> constants = new TreeMap<>();
                Matcher constant = TEXT_CONSTANT.matcher(source);
                while (constant.find()) {
                    constants.put(constant.group(1), constant.group(2));
                }
                for (String argument : mailKindArguments(source)) {
                    String prefix = argument.startsWith("ops:") ? "ops." : "";
                    String expression = argument.startsWith("ops:") ? argument.substring(4) : argument;
                    List<String> passed = forwarded.get(type + "|" + expression);
                    if (passed != null) {
                        kinds.addAll(passed);
                        unused.remove(type + "|" + expression);
                    } else if (expression.matches("\"[^\"]+\"")) {
                        kinds.add(prefix + expression.substring(1, expression.length() - 1));
                    } else if (constants.containsKey(expression)) {
                        kinds.add(prefix + constants.get(expression));
                    } else {
                        unread.add(type + "|" + expression);
                    }
                }
            }
            Set<String> named = new TreeSet<>();
            Matcher key = Pattern.compile("(?m)^kasl\\.audit\\.value\\.mail\\.kind\\.([^=\\s]+)\\s*=")
                    .matcher(dictionary);
            while (key.find()) {
                named.add(key.group(1));
            }

            // Then
            assertThat(unread).as("이메일의 종류를 읽지 못한 발송 호출. FORWARDED_KINDS에 그 자리에 오는 종류를 적으세요")
                    .isEmpty();
            assertThat(unused).as("발송 호출이 없는 FORWARDED_KINDS의 줄")
                    .isEmpty();
            assertThat(named).as("발송하는 이메일의 종류와 그 이름. 그 모듈의 사전에 kasl.audit.value.mail.kind.<종류>를 맞추세요")
                    .isEqualTo(kinds);
        }

        @Test
        @DisplayName("유출 통지문의 수정한 항목으로 남는 대상과 항목마다 이름이 있다")
        void repository_noticeBlocks_haveNames() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Path privacy = root.resolve("backend/kasl-core/src/main/java/dev/isaacwell/kasl/privacy");
            String dictionary = read(
                    root.resolve("backend/kasl-core/src/main/resources/messages/kasl/audit.properties"));
            Set<String> codes = new TreeSet<>();
            for (String file : List.of("IncidentNoticeDraft.java", "IncidentNoticeBlocks.java")) {
                Matcher constant = TEXT_CONSTANT.matcher(read(privacy.resolve(file)));
                while (constant.find()) {
                    codes.add(constant.group(2));
                }
            }
            // 통지 기록에만 남고 통지문의 대상은 아니다
            codes.remove("OTHER_TEXT");

            // When
            Set<String> unnamed = new TreeSet<>(codes);
            unnamed.removeIf(code -> dictionary.contains(
                    "\nkasl.audit.value.privacy.incident.notice-draft.save.blocks_edited." + code + "="));

            // Then
            assertThat(codes).contains("ALL", "POSTING", "subject", "intro", "closing");
            assertThat(unnamed).as("이름이 없는 통지문의 대상이나 항목")
                    .isEmpty();
        }

        private static String read(Path path) throws IOException {
            return Files.readString(path, StandardCharsets.UTF_8);
        }
    }
}
