package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.UploadRejectedException;
import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * 문서 첨부의 형식 검사: 확장자와 매직 바이트를 모두 본다.
 *
 * <p>
 * 받는 형식은 PDF, HWP, HWPX, DOC(X), XLS(X), PPT(X), TXT와, 사이트가 켰을 때의 ZIP이다. 목록에 없는 확장자(HTML, SVG, JS, 실행 파일 등)는 모두 거부한다.
 * 확장자가 목록에 있어도 내용의 앞부분이 그 형식이 아니면 거부한다(확장자 위장). 내용 형식({@code Content-Type})은 올린 쪽이 보낸 값이 아니라 여기서 확장자로 정한 값을 쓴다.
 *
 * <ul>
 * <li>PDF: {@code %PDF-}로 시작.
 * <li>HWP·DOC·XLS·PPT: OLE2 복합 문서의 머리 8바이트. 확장자가 {@code .hwp}여도 내용이 HWPX이면(아래 조건) 받는다: 국가법령정보센터 등이 HWPX 내용을
 * {@code .hwp} 이름으로 내려준다. 이때도 이름은 올린 그대로 두고, 내려받는 이름과 형식이 어긋나지 않게 내용 형식은 {@code application/x-hwp}로 한다. 한글은 확장자가 아니라
 * 내용을 보고 두 형식을 구분해 연다.
 * <li>HWPX·DOCX·XLSX·PPTX: ZIP이고, 목차에 그 형식의 항목이 있다. OOXML은 {@code [Content_Types].xml}과
 * {@code word/}·{@code xl/}·{@code ppt/} 아래 항목, HWPX는 {@code mimetype}이나 {@code version.xml}, 그리고 {@code Contents/} 아래
 * 항목이다. 형식은 목차만 읽어 판정하고 압축은 풀지 않는다.
 * <li>TXT: 다른 형식의 머리로 시작하지 않고 앞 8KB에 NUL 바이트가 없다(UTF-16 BOM으로 시작하면 받는다).
 * </ul>
 *
 * <p>
 * 암호를 건 DOCX·XLSX·PPTX는 ZIP이 아니라 OLE2 파일이 된다. 이 경우는 "받지 않는 형식"이 아니라 "검사할 수 없는 파일"(암호를 풀어 다시 올려 주세요)로 답한다. 암호 걸린
 * PDF·DOC·XLS는 {@code clamd}의 {@code AlertEncrypted}가 잡는다. 암호 걸린 PPT·HWP는 {@code clamd}(1.5.5)가 잡지 못해 지금은 받는다.
 *
 * <p>
 * <b>매크로</b>: 매크로 전용 형식({@code .docm}·{@code .xlsm}·{@code .pptm} 등)은 이름만으로, 새 형식(OOXML) 문서는 내용을 보고 매크로가 들어 있으면
 * {@code macro}로 거부한다. 확장자를 {@code .docx}로 바꿔 올려도 같다. 다음 두 가지를 본다.
 *
 * <ul>
 * <li>항목 이름: {@code vbaProject.bin}, {@code vbaData.xml}, 엑셀 4.0 매크로
 * 시트({@code xl/macrosheets/}·{@code xl/intlMacrosheets/}), 매크로 형식의 내장 문서.
 * <li>{@code [Content_Types].xml}과 관계 파일({@code .rels})에 적힌 매크로의 내용 형식과 관계 종류. 이름을 바꾼 VBA 부분도 여기서 잡힌다.
 * </ul>
 *
 * <p>
 * XML은 압축을 풀어 읽되 양에 상한을 둔다. 압축 폭탄은 풀다가 멈추고 "검사할 수 없는 파일"로 답한다.
 *
 * <p>
 * 옛 형식(OLE2: {@code .doc}·{@code .xls}·{@code .ppt})의 VBA 매크로는 여기서 보지 않는다. {@code clamd}의 {@code AlertOLE2Macros}가 잡고,
 * 업로드는 그 서명({@code Heuristics.OLE2.ContainsMacros…})을 {@code macro}로 답한다.
 *
 * <p>
 * <b>HWP·HWPX의 스크립트는 보지 않는다</b>: 매크로가 없는 보통의 HWP에도 스크립트 저장소({@code Scripts})가 있어, 저장소가 있는지만으로는 매크로 문서를 구분할 수 없다. 구분하려면
 * 스크립트 내용을 해석해야 하는데, 그 비용에 비해 얻는 것이 적다. 매크로 차단의 목적은 운영 주체의 이름으로 매크로 문서를 배포하지 않게 하는 것이라, 적은 비용으로 오탐 없이 막을 수 있는 것만 막는다.
 */
public final class DocumentTypes {

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A,
            (byte) 0xE1};

    private static final byte[] ZIP = {'P', 'K', 0x03, 0x04};

    private static final byte[][] BINARY_HEADS = {PDF, OLE2, ZIP, {'M', 'Z'}, {0x7F, 'E', 'L', 'F'}, {'#', '!'},
            {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE}, {(byte) 0x89, 'P', 'N', 'G'},
            {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, {'G', 'I', 'F', '8'}, {0x1F, (byte) 0x8B}, {'R', 'a', 'r', '!'},
            {'7', 'z', (byte) 0xBC, (byte) 0xAF}};

    private static final int HEAD_LENGTH = 8192;

    private static final int MAX_ZIP_ENTRIES = 20_000;

    /** 매크로를 담는 형식의 확장자. 받는 목록에 없지만, 사유를 "받지 않는 형식"이 아니라 "매크로"로 알린다. */
    private static final Set<String> MACRO_EXTENSIONS = Set.of("docm", "dotm", "xlsm", "xltm", "xlam", "pptm",
            "potm", "ppam", "ppsm", "sldm");

    /** 매크로를 가리키는 내용 형식·관계 종류의 조각(소문자로 비교한다). */
    private static final String[] MACRO_MARKERS = {"vbaproject", "macroenabled", "macrosheet", "vbadata",
            "wordvbadata"};

    /** 압축을 풀어 읽는 XML 하나의 상한. 실제 문서의 {@code [Content_Types].xml}과 관계 파일은 수 KB다. */
    private static final int MAX_XML_BYTES = 256 * 1024;

    /** 압축을 풀어 읽는 XML 전체의 상한. */
    private static final long MAX_XML_TOTAL_BYTES = 4L * 1024 * 1024;

    /**
     * 내용 형식 목록과 관계 파일을 읽는 XML 파서. JDK에 든 구현을 쓰고, DTD와 외부 엔티티를 끈다(XXE). DTD가 든 파일은 읽지 않고 검사할 수 없는 파일로 답한다. 글자 참조(예:
     * <code>&amp;#80;</code>)와 선언된 인코딩(UTF-16 등)은 파서가 풀어 속성 값으로 넘긴다.
     */
    private static final XMLInputFactory XML = createXmlFactory();

    private static XMLInputFactory createXmlFactory() {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        return factory;
    }

    /** HWPX 문서의 본문이 드는 폴더. */
    private static final String HWPX_MARKER = "Contents/";

    private enum Family {
        PDF, OLE2, OOXML, HWPX, TEXT, ZIP
    }

    private record Type(Family family, String contentType, String marker) {
    }

    private static final Map<String, Type> TYPES = Map.ofEntries(
            Map.entry("pdf", new Type(Family.PDF, "application/pdf", "")),
            Map.entry("hwp", new Type(Family.OLE2, "application/x-hwp", "")),
            Map.entry("doc", new Type(Family.OLE2, "application/msword", "")),
            Map.entry("xls", new Type(Family.OLE2, "application/vnd.ms-excel", "")),
            Map.entry("ppt", new Type(Family.OLE2, "application/vnd.ms-powerpoint", "")),
            Map.entry("hwpx", new Type(Family.HWPX, "application/hwp+zip", HWPX_MARKER)),
            Map.entry("docx",
                    new Type(Family.OOXML, "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "word/")),
            Map.entry("xlsx",
                    new Type(Family.OOXML, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xl/")),
            Map.entry("pptx",
                    new Type(Family.OOXML, "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                            "ppt/")),
            Map.entry("txt", new Type(Family.TEXT, "text/plain", "")),
            Map.entry("zip", new Type(Family.ZIP, "application/zip", "")));

    private DocumentTypes() {
    }

    /**
     * 검사를 통과한 문서의 형식.
     *
     * @param extension
     *            확장자(소문자). 저장 이름에 쓴다
     * @param contentType
     *            내려줄 때의 내용 형식
     */
    public record Detected(String extension, String contentType) {
    }

    /**
     * 파일 이름의 확장자와 내용의 앞부분을 검사한다.
     *
     * @param originalName
     *            올릴 때의 파일 이름
     * @param content
     *            내용이 든 파일
     * @param allowZip
     *            ZIP 첨부를 받는지
     * @throws UploadRejectedException
     *             받지 않는 형식이거나 확장자와 내용이 다를 때({@code unsupported}), 암호를 건 OOXML이거나 압축을 너무 많이 풀어야 할
     *             때({@code unscannable}), 매크로가 든 문서일 때({@code macro})
     */
    public static Detected detect(String originalName, Path content, boolean allowZip) throws IOException {
        String extension = extensionOf(originalName);
        if (MACRO_EXTENSIONS.contains(extension)) {
            throw new UploadRejectedException(Reason.MACRO);
        }
        Type type = TYPES.get(extension);
        if (type == null || (type.family() == Family.ZIP && !allowZip)) {
            throw new UploadRejectedException(Reason.UNSUPPORTED);
        }
        byte[] head = readHead(content);
        boolean matches = switch (type.family()) {
            case PDF -> startsWith(head, PDF);
            case OLE2 -> startsWith(head, OLE2) || (extension.equals("hwp") && isHwpx(head, content));
            case ZIP -> startsWith(head, ZIP);
            case OOXML -> {
                if (startsWith(head, OLE2)) {
                    throw new UploadRejectedException(Reason.UNSCANNABLE);
                }
                boolean ooxml = startsWith(head, ZIP) && hasZipEntries(content, "[Content_Types].xml", type.marker());
                if (ooxml) {
                    requireNoMacros(content);
                }
                yield ooxml;
            }
            case HWPX -> isHwpx(head, content);
            case TEXT -> looksLikeText(head);
        };
        if (!matches) {
            throw new UploadRejectedException(Reason.UNSUPPORTED);
        }
        return new Detected(extension, type.contentType());
    }

    /**
     * HWPX의 조건: ZIP이고, 목차에 {@code mimetype}이나 {@code version.xml}과 {@code Contents/} 아래 항목이 있다. 확장자가 {@code .hwpx}일 때와
     * 내용이 HWPX인 {@code .hwp}에 똑같이 쓴다.
     */
    private static boolean isHwpx(byte[] head, Path content) throws IOException {
        return startsWith(head, ZIP)
                && (hasZipEntries(content, "mimetype", HWPX_MARKER)
                        || hasZipEntries(content, "version.xml", HWPX_MARKER));
    }

    /** 마지막 점 뒤의 확장자(소문자). 없으면 빈 문자열. */
    static String extensionOf(String name) {
        String trimmed = name.strip();
        int dot = trimmed.lastIndexOf('.');
        if (dot <= 0 || dot == trimmed.length() - 1) {
            return "";
        }
        return trimmed.substring(dot + 1)
                .toLowerCase(Locale.ROOT);
    }

    private static byte[] readHead(Path content) throws IOException {
        try (InputStream input = Files.newInputStream(content)) {
            return input.readNBytes(HEAD_LENGTH);
        }
    }

    private static boolean startsWith(byte[] head, byte[] magic) {
        return head.length >= magic.length && Arrays.equals(head, 0, magic.length, magic, 0, magic.length);
    }

    /** ZIP의 목차에 그 이름의 항목과 그 폴더 아래의 항목이 모두 있는지. 압축은 풀지 않는다. */
    private static boolean hasZipEntries(Path content, String requiredName, String requiredPrefix) throws IOException {
        boolean nameFound = false;
        boolean prefixFound = false;
        try (ZipFile zip = new ZipFile(content.toFile())) {
            if (zip.size() > MAX_ZIP_ENTRIES) {
                return false;
            }
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements() && !(nameFound && prefixFound)) {
                String name = entries.nextElement()
                        .getName();
                nameFound = nameFound || name.equals(requiredName);
                prefixFound = prefixFound || name.startsWith(requiredPrefix);
            }
        } catch (ZipException e) {
            return false;
        }
        return nameFound && prefixFound;
    }

    /**
     * OOXML 문서 안에 매크로가 있으면 거부한다. 목차를 먼저 보고, 이름으로 알 수 없으면 내용 형식 목록과 관계 파일을 상한 안에서 풀어 본다.
     */
    private static void requireNoMacros(Path content) throws IOException {
        try (ZipFile zip = new ZipFile(content.toFile())) {
            long remaining = MAX_XML_TOTAL_BYTES;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            List<ZipEntry> xmlParts = new ArrayList<>();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName()
                        .toLowerCase(Locale.ROOT);
                if (isMacroPartName(name)) {
                    throw new UploadRejectedException(Reason.MACRO);
                }
                if (name.equals("[content_types].xml") || name.endsWith(".rels")) {
                    xmlParts.add(entry);
                }
            }
            for (ZipEntry entry : xmlParts) {
                byte[] xml = readBounded(zip, entry, (int) Math.min(MAX_XML_BYTES, remaining));
                remaining -= xml.length;
                if (declaresMacro(xml)) {
                    throw new UploadRejectedException(Reason.MACRO);
                }
            }
        } catch (ZipException e) {
            throw new UploadRejectedException(Reason.UNSUPPORTED);
        }
    }

    /**
     * XML로 읽어 속성 값(내용 형식의 {@code ContentType}, 관계의 {@code Type}·{@code Target})과 글에 매크로 표시가 있는지 본다. 글자 그대로 찾으면 글자 참조나
     * UTF-16으로 적은 표시를 놓친다. 읽을 수 없거나 DTD가 있으면 검사할 수 없는 파일이다.
     */
    private static boolean declaresMacro(byte[] xml) {
        XMLStreamReader reader = null;
        try {
            reader = XML.createXMLStreamReader(new ByteArrayInputStream(xml));
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.DTD || event == XMLStreamConstants.ENTITY_REFERENCE) {
                    throw new UploadRejectedException(Reason.UNSCANNABLE);
                }
                if (event == XMLStreamConstants.START_ELEMENT) {
                    for (int index = 0; index < reader.getAttributeCount(); index++) {
                        if (hasMacroMarker(reader.getAttributeValue(index))) {
                            return true;
                        }
                    }
                } else if ((event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA)
                        && hasMacroMarker(reader.getText())) {
                    return true;
                }
            }
            return false;
        } catch (XMLStreamException | RuntimeException e) {
            if (e instanceof UploadRejectedException rejected) {
                throw rejected;
            }
            throw new UploadRejectedException(Reason.UNSCANNABLE);
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (XMLStreamException e) {
                    // 메모리의 바이트를 읽었으므로 닫다 실패해도 남는 것이 없다.
                }
            }
        }
    }

    private static boolean hasMacroMarker(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        for (String marker : MACRO_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMacroPartName(String lowerName) {
        String base = lowerName.substring(lowerName.lastIndexOf('/') + 1);
        if (base.equals("vbaproject.bin") || base.equals("vbadata.xml")) {
            return true;
        }
        if (lowerName.startsWith("xl/macrosheets/") || lowerName.startsWith("xl/intlmacrosheets/")) {
            return true;
        }
        // 문서 안에 내장한 매크로 형식의 문서(예: word/embeddings/표.xlsm)
        return lowerName.contains("/embeddings/") && MACRO_EXTENSIONS.contains(extensionOf(base));
    }

    /**
     * 항목 하나를 상한까지만 풀어 읽는다. 상한을 넘으면(압축 폭탄이거나 지나치게 큰 XML) 검사할 수 없는 파일로 답한다.
     */
    private static byte[] readBounded(ZipFile zip, ZipEntry entry, int limit) throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            byte[] bytes = input.readNBytes(limit + 1);
            if (bytes.length > limit) {
                throw new UploadRejectedException(Reason.UNSCANNABLE);
            }
            return bytes;
        } catch (ZipException e) {
            throw new UploadRejectedException(Reason.UNSUPPORTED);
        }
    }

    private static boolean looksLikeText(byte[] head) {
        if (head.length >= 2 && ((head[0] == (byte) 0xFF && head[1] == (byte) 0xFE)
                || (head[0] == (byte) 0xFE && head[1] == (byte) 0xFF))) {
            return true;
        }
        for (byte[] magic : BINARY_HEADS) {
            if (startsWith(head, magic)) {
                return false;
            }
        }
        for (byte value : head) {
            if (value == 0) {
                return false;
            }
        }
        return true;
    }
}
