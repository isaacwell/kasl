package dev.isaacwell.kasl.repotools.checklaws;

import java.io.IOException;
import java.io.StringReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import dev.isaacwell.kasl.repotools.checkpins.Http;

/**
 * 국가법령정보센터 Open API. 등록한 PC에서만 응답한다.
 *
 * <ul>
 * <li>등록하지 않은 곳에서 부르면 상태 200에 실패 문구가 온다. 0건과 함께 "확인하지 못함"으로 다룬다: 같다고 보면 개정을 놓친다.
 * <li>인증 값은 주소의 질의 문자열에 들어간다. 주소를 알림에 적지 않고, 알림에 든 인증 값은 가린다.
 * <li>행정규칙은 시행 예정을 조회할 수 없어 현행만 온다.
 * </ul>
 */
final class OpenLawSource implements LawSource {

    /** 인증 값을 받는 환경 변수. */
    static final String KEY_ENV = "KASL_LAW_API_KEY";

    private static final String ENDPOINT = "https://www.law.go.kr/DRF/lawSearch.do";

    private static final String HOST = "www.law.go.kr";

    /** 한 번에 받는 가장 많은 건수(공식 안내의 상한). */
    private static final int DISPLAY = 100;

    private final Http http;

    private final String key;

    OpenLawSource(Http http, String key) {
        this.http = http;
        this.key = key;
    }

    @Override
    public List<Version> versions(LawList.Row row) {
        boolean rule = row.kind() == LawList.Kind.ADMRUL;
        String id = Objects.requireNonNull(row.id());
        String url = ENDPOINT + "?OC=" + encode(key) + "&type=XML&display=" + DISPLAY + (rule
                ? "&target=admrul&nw=1&query=" + encode("\"" + row.name() + "\"")
                : "&target=eflaw&nw=" + encode("2,3") + "&LID=" + encode(id));
        try {
            Http.Response response = http.get(url, Map.of());
            if (response.status() != 200) {
                throw new Http.Unreachable(HOST + "가 " + response.status() + "로 답했습니다");
            }
            return rule
                    ? versions(response.body(), id, "행정규칙ID", "발령번호", "발령일자")
                    : versions(response.body(), id, "법령ID", "공포번호", "공포일자");
        } catch (Http.Unreachable e) {
            throw new Http.Unreachable(String.valueOf(e.getMessage())
                    .replace(encode(key), "***")
                    .replace(key, "***"));
        }
    }

    private static List<Version> versions(String body, String id, String idTag, String numberTag, String dateTag) {
        Element root = parse(body);
        String failure = text(root, "result");
        if (failure != null) {
            throw new Http.Unreachable(HOST + "가 조회를 받지 않았습니다: " + failure);
        }
        List<Version> versions = new ArrayList<>();
        int items = 0;
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element item)) {
                continue;
            }
            String itemId = text(item, idTag);
            if (itemId == null) {
                continue;
            }
            items++;
            if (unpadded(itemId).equals(unpadded(id))) {
                versions.add(new Version(unpadded(required(item, numberTag)), date(item, dateTag), date(item,
                        "시행일자")));
            }
        }
        String total = text(root, "totalCnt");
        if (total == null || !total.equals(String.valueOf(items))) {
            throw new Http.Unreachable(HOST + "의 응답이 다 오지 않았습니다(전체 " + total + "건, 받은 것 " + items + "건)");
        }
        if (versions.isEmpty()) {
            throw new Http.Unreachable(HOST + "에서 찾지 못했습니다(ID " + id + ")");
        }
        return List.copyOf(versions);
    }

    /** DOCTYPE이 있으면 읽지 않는다(바깥 응답이 이 PC의 파일이나 다른 주소를 읽게 하지 못하게). */
    private static Element parse(String body) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            Document document = builder.parse(new InputSource(new StringReader(body)));
            return document.getDocumentElement();
        } catch (SAXException e) {
            throw new Http.Unreachable(HOST + "의 응답을 XML로 읽지 못했습니다");
        } catch (ParserConfigurationException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 바로 아래 요소의 글. 없거나 비었으면 null. */
    private static @Nullable String text(Element parent, String tag) {
        NodeList children = parent.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element child && child.getTagName()
                    .equals(tag)) {
                String text = child.getTextContent()
                        .strip();
                return text.isEmpty() ? null : text;
            }
        }
        return null;
    }

    private static String required(Element item, String tag) {
        String text = text(item, tag);
        if (text == null) {
            throw new Http.Unreachable(HOST + "의 응답에 " + tag + "가 없습니다");
        }
        return text;
    }

    private static LocalDate date(Element item, String tag) {
        String text = required(item, tag);
        try {
            return LocalDate.parse(text.replaceAll("[.\\-\\s]", ""), DateTimeFormatter.BASIC_ISO_DATE);
        } catch (DateTimeException e) {
            throw new Http.Unreachable(HOST + "의 응답에서 " + tag + "를 날짜로 읽지 못했습니다: " + text);
        }
    }

    /** 앞의 0을 뺀다(부령·위원회규칙의 번호는 00672처럼 온다). */
    private static String unpadded(String number) {
        return number.replaceFirst("^0+(?=\\d)", "");
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
