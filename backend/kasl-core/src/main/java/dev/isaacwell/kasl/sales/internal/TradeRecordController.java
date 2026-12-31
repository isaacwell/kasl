package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.sales.StoredTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecords;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 분리 보관한 거래 기록의 조회 API. 최고관리자 전용이고 재인증이 필요하다. 찾기와 열기는 개인정보 열람 기록에 남는다(찾은 말은 남기지 않는다). 고치거나 지우는 API는 없다: 기간이 지나면 시스템이
 * 지운다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class TradeRecordController {

    /** 관리 API의 주소. */
    public static final String PATH = "/api/admin/trade-records";

    /** 열람 기록에 남는 화면의 이름(관리자 메뉴의 키와 같다). */
    private static final String MENU = "trade-records";

    private final TradeRecords records;

    private final MessageSource messages;

    /**
     * @param records
     *            거래 기록의 보관
     * @param messages
     *            문구
     */
    public TradeRecordController(TradeRecords records, MessageSource messages) {
        this.records = records;
        this.messages = messages;
    }

    /**
     * 기록을 찾는다. 찾는 말 없이 전체를 훑어볼 수는 없다: 구매자의 요청이나 분쟁의 대상인 기록만 연다.
     *
     * @param q
     *            이름, 전자우편주소, 전화번호, 거래 번호의 일부
     */
    @GetMapping(PATH)
    @PersonalDataMenu(value = MENU, superAdminScreen = true)
    PageResponse<TradeRecordSummaryView> search(@RequestParam String q, PageRequestParams page) {
        List<TradeRecordSummaryView> items = records.search(q, page.offset(), page.size())
                .stream()
                .map(record -> new TradeRecordSummaryView(record.id(), record.reference(), record.name(), kinds(record),
                        date(record), record.expiresOn()))
                .toList();
        return PageResponse.of(items, page, records.count(q));
    }

    /** 기록 하나를 연다. 응답은 저장하지 않는다. */
    @GetMapping(PATH + "/{id}")
    @PersonalDataMenu(value = MENU, superAdminScreen = true)
    ResponseEntity<TradeRecordDetailView> open(@PathVariable long id) {
        StoredTradeRecord record = records.find(id)
                .orElseThrow(NotFoundException::new);
        List<TradeRecordFieldView> fields = record.fields()
                .stream()
                .map(field -> new TradeRecordFieldView(text(field.labelKey()), field.value()))
                .toList();
        List<String> bases = record.kinds()
                .stream()
                .sorted()
                .map(kind -> text(kind.basisKey()))
                .toList();
        List<RelatedTradeRecordView> related = records.related(record)
                .stream()
                .map(other -> new RelatedTradeRecordView(other.id(), kinds(other), date(other), other.expiresOn()))
                .toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new TradeRecordDetailView(record.id(), record.reference(), record.name(), record.email(), record
                        .phone(), record.address(), kinds(record), bases, date(record),
                        KstTime
                                .toDate(record.separatedAt()),
                        record.expiresOn(), records.held(record), fields, related));
    }

    private List<String> kinds(StoredTradeRecord record) {
        return record.kinds()
                .stream()
                .sorted()
                .map(TradeRecordKind::labelKey)
                .map(this::text)
                .toList();
    }

    private static LocalDate date(StoredTradeRecord record) {
        return KstTime.toDate(record.completedAt());
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }

    /**
     * 찾은 기록 한 줄.
     *
     * @param id
     *            번호
     * @param reference
     *            주문 번호 등
     * @param name
     *            구매자의 이름. 받지 않았으면 {@code null}
     * @param kinds
     *            종류의 이름
     * @param completedOn
     *            거래가 끝난 날
     * @param expiresOn
     *            파기 예정일
     */
    public record TradeRecordSummaryView(long id, String reference, @Nullable String name, List<String> kinds,
            LocalDate completedOn, LocalDate expiresOn) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return TradeRecords.HOLD_TYPE + ":" + id;
        }
    }

    /**
     * 거래 번호가 같은 다른 기록. 구매자의 정보는 넣지 않는다: 거래 번호가 같아도 다른 거래일 수 있어, 확인하려면 그 기록을 연다(열람 기록이 남는다).
     *
     * @param id
     *            번호
     * @param kinds
     *            종류의 이름
     * @param completedOn
     *            거래가 끝난 날
     * @param expiresOn
     *            파기 예정일
     */
    public record RelatedTradeRecordView(long id, List<String> kinds, LocalDate completedOn, LocalDate expiresOn) {
    }

    /**
     * 연 기록.
     *
     * @param id
     *            번호
     * @param reference
     *            주문 번호 등
     * @param name
     *            구매자의 이름. 받지 않았으면 {@code null}
     * @param email
     *            전자우편주소. 받지 않았으면 {@code null}
     * @param phone
     *            전화번호. 받지 않았으면 {@code null}
     * @param address
     *            주소. 받지 않았으면 {@code null}
     * @param kinds
     *            종류의 이름
     * @param bases
     *            보존의 근거와 기간
     * @param completedOn
     *            거래가 끝난 날
     * @param separatedOn
     *            분리한 날
     * @param expiresOn
     *            파기 예정일
     * @param held
     *            법적 보류가 걸려 파기 예정일이 지나도 지우지 않는지
     * @param fields
     *            거래의 내용
     * @param related
     *            거래 번호가 같은 다른 기록. 먼저 끝난 것부터
     */
    public record TradeRecordDetailView(long id, String reference, @Nullable String name, @Nullable String email,
            @Nullable String phone, @Nullable String address, List<String> kinds, List<String> bases,
            LocalDate completedOn, LocalDate separatedOn, LocalDate expiresOn, boolean held,
            List<TradeRecordFieldView> fields, List<RelatedTradeRecordView> related) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return TradeRecords.HOLD_TYPE + ":" + id;
        }
    }

    /**
     * 거래 내용의 한 칸.
     *
     * @param label
     *            칸의 이름
     * @param value
     *            값
     */
    public record TradeRecordFieldView(String label, String value) {
    }
}
