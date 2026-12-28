package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraftGenerator.Wording;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeContent;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.MessageSource;

/**
 * 유출 통지문을 메일과 홈페이지 게시문으로 만든다. 미리보기, 테스트 발송, 실제 발송이 모두 {@link #compose}를 거치므로 관리자가 확인한 글과 받는 사람이 보는 글이 같다. 칸의 제목과 맨 끝의
 * 안내는 여기서 붙이고 관리자가 고칠 수 없다. 메일에는 링크를 넣지 않는다(비슷한 피싱 메일과 가르게 한다).
 */
@ModuleApi
public class IncidentNoticeMail {

    private static final String KEY = "kasl.mail.privacy-incident.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final MessageSource messages;

    /**
     * @param composer
     *            메일 만들기
     * @param outbox
     *            발송 대기
     * @param messages
     *            칸의 제목
     */
    public IncidentNoticeMail(MailComposer composer, MailOutbox outbox, MessageSource messages) {
        this.composer = composer;
        this.outbox = outbox;
        this.messages = messages;
    }

    /** 그 언어의 사이트 이름. */
    public String siteLabel(Locale locale) {
        return composer.siteLabel(locale);
    }

    /** 묶음의 메일이 누구에게 가지 못했는지 이제 알 수 없는지({@link MailOutbox#recipientsForgotten}). */
    boolean recipientsForgotten(long batchId) {
        return outbox.recipientsForgotten(batchId);
    }

    /** 이 주소 가운데 묶음의 메일이 닿은 주소({@link MailOutbox#reachedInBatch}). */
    Set<String> reachedInBatch(long batchId, Collection<String> addresses) {
        return outbox.reachedInBatch(batchId, addresses);
    }

    /**
     * 통지 메일을 만든다. 비어 있는 칸은 넣지 않는다.
     *
     * @param address
     *            받는 주소
     * @param locale
     *            통지문의 언어
     * @param wording
     *            유출 가능성인지와 사고의 유형(칸의 제목이 다르다)
     * @param text
     *            통지문
     */
    public MailMessage compose(String address, Locale locale, Wording wording, DraftText text) {
        MailTemplate.Builder builder = MailTemplate.builder(KEY + "subject", text.subject());
        for (Map.Entry<String, String> block : text.blocks()
                .entrySet()) {
            if (block.getValue()
                    .isBlank()) {
                continue;
            }
            if (hasHeading(block.getKey())) {
                builder.paragraph(headingKey(block.getKey(), wording), headingWords(wording, locale));
            }
            builder.paragraph(KEY + "text", block.getValue());
        }
        builder.paragraph(KEY + "no-link");
        return composer.compose(address, locale, builder.build());
    }

    /** 메일이 아닌 곳(홈페이지, 문자, 서면)에 쓰는 글: 사이트 이름을 붙인 제목과 메일 끝의 안내가 없다. */
    public NoticeContent plain(Locale locale, Wording wording, DraftText text) {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> block : text.blocks()
                .entrySet()) {
            if (block.getValue()
                    .isBlank()) {
                continue;
            }
            if (!body.isEmpty()) {
                body.append("\n\n");
            }
            if (hasHeading(block.getKey())) {
                body.append(heading(block.getKey(), wording, locale))
                        .append('\n');
            }
            body.append(block.getValue());
        }
        return new NoticeContent(text.subject(), body.toString());
    }

    /** 칸 → 고정된 제목. 머리말과 맺음말은 제목이 없어 들어 있지 않다. */
    public Map<String, String> headings(Locale locale, Wording wording) {
        Map<String, String> headings = new LinkedHashMap<>();
        for (String id : IncidentNoticeBlocks.ORDER) {
            if (hasHeading(id)) {
                headings.put(id, heading(id, wording, locale));
            }
        }
        return headings;
    }

    /** 통지 한 번에 보낼 메일의 묶음을 연다. 몇 명에게 전송됐고 몇 명에게 실패했는지 통지 기록에 보인다. */
    public long openBatch(int total) {
        return outbox.openBatch(total);
    }

    /** 만든 메일을 묶음에 담아 발송 대기에 넣는다. 받는 주소는 기록하지 않는다. */
    public void enqueue(long batchId, String outboxKind, MailMessage message) {
        outbox.enqueueInBatch(batchId, outboxKind, message);
    }

    private static boolean hasHeading(String block) {
        return !IncidentNoticeBlocks.INTRO.equals(block) && !IncidentNoticeBlocks.CLOSING.equals(block);
    }

    private static String headingKey(String block, Wording wording) {
        boolean differs = IncidentNoticeBlocks.LEAKED_ITEMS.equals(block) || IncidentNoticeBlocks.WHEN_AND_HOW.equals(
                block);
        return KEY + "label." + block + (wording.possible() && differs ? ".possibility" : "");
    }

    /** 제목에 넣는 말: {0} "유출된", {1} "유출". */
    private Object[] headingWords(Wording wording, Locale locale) {
        return new Object[]{IncidentNoticeDraftGenerator.typeWord(messages, wording.type(), "past", locale),
                IncidentNoticeDraftGenerator.typeWord(messages, wording.type(), "noun", locale)};
    }

    private String heading(String block, Wording wording, Locale locale) {
        String key = headingKey(block, wording);
        String found = messages.getMessage(key, headingWords(wording, locale), key, locale);
        return found == null ? key : found;
    }
}
