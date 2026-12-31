package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.UploadRejectedException.Reason;
import dev.isaacwell.kasl.files.internal.DocumentTypes;
import dev.isaacwell.kasl.files.internal.DocumentTypes.Detected;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentTypesTest {

    private static final byte[] PDF = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    private static final byte[] OLE2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A,
            (byte) 0xE1, 0, 0, 0, 0};

    private static final byte[] EXECUTABLE = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

    @TempDir
    private Path dir;

    private Path createFile(byte[] content) throws IOException {
        return Files.write(Files.createTempFile(dir, "upload", ".part"), content);
    }

    private static byte[] createZip(String... entryNames) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : entryNames) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("x".getBytes(StandardCharsets.US_ASCII));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    /** OOXML 문서의 기본 내용 형식 목록. 매크로가 없는 문서의 것이다. */
    private static final String CONTENT_TYPES = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
            <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
            <Override PartName="/word/document.xml" \
            ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
            """;

    /** 항목 이름과 내용으로 ZIP을 만든다. 넣은 순서대로 들어간다. */
    private static byte[] createZip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    /** 매크로 없는 DOCX의 항목에 주어진 항목을 더한다. 매크로 부분은 빈 바이트면 충분하다(실제 매크로를 넣지 않는다). */
    private static byte[] createDocx(Map<String, byte[]> extra) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("[Content_Types].xml", CONTENT_TYPES.getBytes(StandardCharsets.UTF_8));
        entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
        entries.putAll(extra);
        return createZip(entries);
    }

    private static Reason rejectionOf(String name, Path file) {
        try {
            DocumentTypes.detect(name, file, DocumentType.DEFAULTS);
        } catch (UploadRejectedException e) {
            return e.reason();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("거부해야 할 파일을 받았습니다: " + name);
    }

    @Nested
    @DisplayName("detect 매크로 테스트")
    class DetectMacroTest {

        @ParameterizedTest
        @ValueSource(strings = {"보고서.docm", "서식.dotm", "예산.xlsm", "서식.xltm", "추가기능.xlam", "발표.pptm", "서식.potm",
                "추가기능.ppam", "쇼.ppsm", "슬라이드.sldm", "대문자.DOCM"})
        @DisplayName("매크로 전용 형식은 내용과 관계없이 매크로로 거부한다")
        void detect_macroExtension_rejectedAsMacro(String name) throws IOException {
            // Given
            Path file = createFile(createDocx(Map.of()));

            // When
            Reason reason = rejectionOf(name, file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @ParameterizedTest
        @ValueSource(strings = {"word/vbaProject.bin", "word/VBAPROJECT.BIN", "word/vbaData.xml",
                "word/embeddings/표.xlsm"})
        @DisplayName("확장자를 DOCX로 바꿔도 안에 매크로 부분이 있으면 거부한다")
        void detect_docxWithMacroPart_rejectedAsMacro(String part) throws IOException {
            // Given
            Path file = createFile(createDocx(Map.of(part, new byte[0])));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("엑셀 4.0 매크로 시트가 든 XLSX는 거부한다")
        void detect_xlsxWithMacroSheet_rejectedAsMacro() throws IOException {
            // Given
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", "<Types/>".getBytes(StandardCharsets.UTF_8));
            entries.put("xl/workbook.xml", "<workbook/>".getBytes(StandardCharsets.UTF_8));
            entries.put("xl/macrosheets/sheet1.xml", "<xm:macrosheet/>".getBytes(StandardCharsets.UTF_8));
            Path file = createFile(createZip(entries));

            // When
            Reason reason = rejectionOf("예산.xlsx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("이름을 바꾼 VBA 부분도 내용 형식 목록에 매크로 형식이 있으면 거부한다")
        void detect_renamedVbaPartDeclaredInContentTypes_rejectedAsMacro() throws IOException {
            // Given
            String contentTypes = CONTENT_TYPES.replace("</Types>",
                    "<Default Extension=\"bin\" ContentType=\"application/vnd.ms-office.vbaProject\"/></Types>");
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", contentTypes.getBytes(StandardCharsets.UTF_8));
            entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
            entries.put("word/data7.bin", new byte[0]);
            Path file = createFile(createZip(entries));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("관계 파일이 매크로 부분을 가리키면 거부한다")
        void detect_relationshipToVbaProject_rejectedAsMacro() throws IOException {
            // Given
            String rels = "<Relationships><Relationship Id=\"rId9\" "
                    + "Type=\"http://schemas.microsoft.com/office/2006/relationships/vbaProject\" Target=\"x.bin\"/>"
                    + "</Relationships>";
            Path file = createFile(createDocx(
                    Map.of("word/_rels/document.xml.rels", rels.getBytes(StandardCharsets.UTF_8))));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @ParameterizedTest
        @ValueSource(strings = {"application/vnd.ms-word.document.macro&#69;nabled.main+xml",
                "application/vnd.ms-office.vba&#x50;roject", "application/vnd.ms-office.VBAPROJECT",
                "application/vnd.ms-office.&#118;&#98;&#97;Project"})
        @DisplayName("내용 형식 목록의 매크로 표시를 문자 참조나 대문자로 적어도 거부한다")
        void detect_contentTypeWithCharacterReference_rejectedAsMacro(String contentType) throws IOException {
            // Given
            String contentTypes = CONTENT_TYPES.replace("</Types>",
                    "<Default Extension=\"bin\" ContentType=\"" + contentType + "\"/></Types>");
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", contentTypes.getBytes(StandardCharsets.UTF_8));
            entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
            entries.put("word/v.bin", new byte[0]);
            Path file = createFile(createZip(entries));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("관계 파일의 매크로 표시를 문자 참조로 적어도 거부한다")
        void detect_relationshipWithCharacterReference_rejectedAsMacro() throws IOException {
            // Given
            String rels = "<Relationships><Relationship Id=\"rId9\" "
                    + "Type=\"http://schemas.microsoft.com/office/2006/relationships/vba&#80;roject\" Target=\"v.bin\"/>"
                    + "</Relationships>";
            Path file = createFile(createDocx(
                    Map.of("word/_rels/document.xml.rels", rels.getBytes(StandardCharsets.UTF_8))));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @ParameterizedTest
        @ValueSource(strings = {"UTF-16", "UTF-16LE", "UTF-16BE"})
        @DisplayName("UTF-16으로 적은 내용 형식 목록의 매크로 표시도 거부한다(BOM이 있든 없든)")
        void detect_utf16ContentTypes_rejectedAsMacro(String charset) throws IOException {
            // Given: UTF-16은 BOM을 붙이고, UTF-16LE·BE는 BOM 없이 쓴다
            String contentTypes = CONTENT_TYPES.replace("encoding=\"UTF-8\"", "encoding=\"" + charset + "\"")
                    .replace("</Types>",
                            "<Default Extension=\"bin\" ContentType=\"application/vnd.ms-office.vbaProject\"/></Types>");
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", contentTypes.getBytes(Charset.forName(charset)));
            entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
            entries.put("word/v.bin", new byte[0]);
            Path file = createFile(createZip(entries));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.MACRO);
        }

        @Test
        @DisplayName("DTD가 든 관계 파일은 풀지 않고 검사할 수 없는 파일로 답한다(외부 엔티티를 읽지 않는다)")
        void detect_relationshipWithDtd_rejectedAsUnscannable() throws IOException {
            // Given
            String rels = "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY m SYSTEM \"file:///etc/hostname\">]>"
                    + "<Relationships><Relationship Id=\"rId1\" Type=\"&m;\" Target=\"x\"/></Relationships>";
            Path file = createFile(createDocx(
                    Map.of("word/_rels/document.xml.rels", rels.getBytes(StandardCharsets.UTF_8))));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSCANNABLE);
        }

        @Test
        @DisplayName("XML로 읽을 수 없는 내용 형식 목록은 검사할 수 없는 파일로 답한다")
        void detect_malformedContentTypes_rejectedAsUnscannable() throws IOException {
            // Given
            Map<String, byte[]> entries = new LinkedHashMap<>();
            entries.put("[Content_Types].xml", "<Types><Default".getBytes(StandardCharsets.UTF_8));
            entries.put("word/document.xml", "<w:document/>".getBytes(StandardCharsets.UTF_8));
            Path file = createFile(createZip(entries));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSCANNABLE);
        }

        @Test
        @DisplayName("매크로가 없는 DOCX는 관계 파일이 있어도 받는다")
        void detect_docxWithoutMacro_accepted() throws IOException {
            // Given
            String rels = "<Relationships><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/"
                    + "officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>";
            Path file = createFile(createDocx(Map.of("word/_rels/document.xml.rels",
                    rels.getBytes(StandardCharsets.UTF_8), "word/media/image1.png", new byte[]{1, 2, 3})));

            // When
            Detected detected = DocumentTypes.detect("보고서.docx", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected.extension()).isEqualTo("docx");
        }

        @Test
        @DisplayName("풀면 커지는 내용 형식 목록(압축 폭탄)은 끝까지 풀지 않고 검사할 수 없는 파일로 답한다")
        void detect_contentTypesZipBomb_rejectedAsUnscannable() throws IOException {
            // Given: 풀면 64MB가 되는 [Content_Types].xml (압축하면 수십 KB)
            byte[] huge = new byte[64 * 1024 * 1024];
            Arrays.fill(huge, (byte) ' ');
            Path file = createFile(createZip(Map.of("[Content_Types].xml", huge, "word/document.xml", new byte[0])));

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSCANNABLE);
        }

        @Test
        @DisplayName("매크로 부분이 있어도 ZIP이 깨졌으면 받지 않는 형식으로 답한다")
        void detect_truncatedZipWithMacro_rejectedAsUnsupported() throws IOException {
            // Given: 끝의 목차가 잘린 ZIP
            byte[] whole = createDocx(Map.of("word/vbaProject.bin", new byte[0]));
            byte[] truncated = Arrays.copyOf(whole, whole.length - 30);
            Path file = createFile(truncated);

            // When
            Reason reason = rejectionOf("보고서.docx", file);

            // Then
            assertThat(reason).isEqualTo(Reason.UNSUPPORTED);
        }
    }

    @Nested
    @DisplayName("detect 테스트")
    class DetectTest {

        @Test
        @DisplayName("PDF는 확장자와 머리 글자가 맞으면 받고 내용 형식을 서버가 정한다")
        void detect_pdf_returnsPdfContentType() throws IOException {
            // Given
            Path file = createFile(PDF);

            // When
            Detected detected = DocumentTypes.detect("안내문.PDF", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected).isEqualTo(new Detected("pdf", "application/pdf"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"안내.hwp", "회의록.doc", "예산.xls", "발표.ppt"})
        @DisplayName("HWP·DOC·XLS·PPT는 OLE2 복합 문서의 머리가 있으면 받는다")
        void detect_ole2Documents_accepted(String name) throws IOException {
            // Given
            Path file = createFile(OLE2);

            // When
            Detected detected = DocumentTypes.detect(name, file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected.extension()).isEqualTo(name.substring(name.lastIndexOf('.') + 1));
        }

        @Test
        @DisplayName("DOCX는 ZIP 안에 OOXML의 표시가 있으면 받는다")
        void detect_docxWithOoxmlEntries_accepted() throws IOException {
            // Given
            Path file = createFile(createDocx(Map.of()));

            // When
            Detected detected = DocumentTypes.detect("보고서.docx", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected.extension()).isEqualTo("docx");
        }

        @Test
        @DisplayName("HWPX는 ZIP 안에 mimetype과 Contents 항목이 있으면 받는다")
        void detect_hwpxWithEntries_accepted() throws IOException {
            // Given
            Path file = createFile(createZip("mimetype", "Contents/content.hpf"));

            // When
            Detected detected = DocumentTypes.detect("공문.hwpx", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected.contentType()).isEqualTo("application/hwp+zip");
        }

        @ParameterizedTest
        @ValueSource(strings = {"mimetype", "version.xml"})
        @DisplayName("확장자가 HWP여도 내용이 HWPX이면 받고 이름에 맞춘 내용 형식을 쓴다")
        void detect_hwpxContentWithHwpExtension_accepted(String header) throws IOException {
            // Given
            Path file = createFile(createZip(header, "Contents/section0.xml"));

            // When
            Detected detected = DocumentTypes.detect("법령.hwp", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected).isEqualTo(new Detected("hwp", "application/x-hwp"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"mimetype", "Contents/section0.xml"})
        @DisplayName("확장자가 HWP인 ZIP에 HWPX의 표시가 하나라도 없으면 받지 않는다")
        void detect_zipWithHwpExtensionMissingHwpxEntries_rejected(String onlyEntry) throws IOException {
            // Given
            Path file = createFile(createZip(onlyEntry, "payload.exe"));

            // When & Then
            assertThat(rejectionOf("법령.hwp", file)).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("ZIP을 켠 사이트에서도 확장자만 HWP로 바꾼 일반 ZIP은 받지 않는다")
        void detect_plainZipRenamedToHwp_rejected() throws IOException {
            // Given
            Path file = createFile(createZip("payload.exe"));

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("법령.hwp", file, Set.of(DocumentType.values())))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @ParameterizedTest
        @ValueSource(strings = {"회의록.doc", "예산.xls", "발표.ppt"})
        @DisplayName("HWPX 내용은 HWP 이름일 때만 받는다: DOC·XLS·PPT 이름이면 받지 않는다")
        void detect_hwpxContentWithOtherOle2Extension_rejected(String name) throws IOException {
            // Given
            Path file = createFile(createZip("mimetype", "Contents/section0.xml"));

            // When & Then
            assertThat(rejectionOf(name, file)).isEqualTo(Reason.UNSUPPORTED);
        }

        @Test
        @DisplayName("확장자만 DOCX로 바꾼 일반 ZIP은 받지 않는다")
        void detect_plainZipRenamedToDocx_rejected() throws IOException {
            // Given
            Path file = createFile(createZip("payload.exe"));

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("보고서.docx", file, Set.of(DocumentType.values())))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @Test
        @DisplayName("확장자만 PDF로 바꾼 실행 파일은 받지 않는다(확장자 위장)")
        void detect_executableRenamedToPdf_rejected() throws IOException {
            // Given
            Path file = createFile(EXECUTABLE);

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("안내문.pdf", file, DocumentType.DEFAULTS))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @Test
        @DisplayName("PDF 내용에 HWP 확장자를 붙이면 받지 않는다(매직 바이트 불일치)")
        void detect_pdfContentWithHwpExtension_rejected() throws IOException {
            // Given
            Path file = createFile(PDF);

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("안내문.hwp", file, DocumentType.DEFAULTS))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @ParameterizedTest
        @ValueSource(strings = {"page.html", "page.htm", "logo.svg", "app.js", "setup.exe", "run.sh", "확장자없음",
                "photo.jpg", "archive.pdf.exe"})
        @DisplayName("허용 목록에 없는 확장자는 내용과 관계없이 받지 않는다")
        void detect_extensionNotAllowed_rejected(String name) throws IOException {
            // Given
            Path file = createFile(PDF);

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect(name, file, Set.of(DocumentType.values())))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @Test
        @DisplayName("ZIP은 기본으로 받지 않는다")
        void detect_zipByDefault_rejected() throws IOException {
            // Given
            Path file = createFile(createZip("a.txt"));

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("자료.zip", file, DocumentType.DEFAULTS))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }

        @Test
        @DisplayName("사이트가 ZIP을 켰으면 ZIP을 받는다")
        void detect_zipWhenAllowed_accepted() throws IOException {
            // Given
            Path file = createFile(createZip("a.txt"));

            // When
            Detected detected = DocumentTypes.detect("자료.zip", file, Set.of(DocumentType.values()));

            // Then
            assertThat(detected.contentType()).isEqualTo("application/zip");
        }

        @Test
        @DisplayName("암호를 건 DOCX(OLE2로 싸인 파일)는 검사할 수 없는 파일로 답한다")
        void detect_encryptedDocx_rejectedAsUnscannable() throws IOException {
            // Given
            Path file = createFile(OLE2);

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("급여.xlsx", file, DocumentType.DEFAULTS))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSCANNABLE));
        }

        @Test
        @DisplayName("TXT는 글자로 된 내용이면 받는다")
        void detect_plainText_accepted() throws IOException {
            // Given
            Path file = createFile("안내 말씀드립니다.\n".getBytes(StandardCharsets.UTF_8));

            // When
            Detected detected = DocumentTypes.detect("안내.txt", file, DocumentType.DEFAULTS);

            // Then
            assertThat(detected.contentType()).isEqualTo("text/plain");
        }

        @Test
        @DisplayName("확장자만 TXT로 바꾼 이진 파일은 받지 않는다")
        void detect_binaryRenamedToTxt_rejected() throws IOException {
            // Given
            Path file = createFile(EXECUTABLE);

            // When & Then
            assertThatThrownBy(() -> DocumentTypes.detect("안내.txt", file, DocumentType.DEFAULTS))
                    .isInstanceOfSatisfying(UploadRejectedException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED));
        }
    }
}
