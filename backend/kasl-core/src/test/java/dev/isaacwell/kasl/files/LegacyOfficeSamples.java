package dev.isaacwell.kasl.files;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.apache.poi.hssf.record.crypto.Biff8EncryptionKey;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.poifs.filesystem.DirectoryEntry;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;

/**
 * 옛 형식(OLE2) 문서의 테스트 견본을 테스트가 돌 때 만든다. 인터넷에서 받은 견본은 저장소에 넣지 않으므로, 매크로·암호를 검사기가 알아보는 데 필요한 최소 구조만 만든다.
 *
 * <ul>
 * <li>VBA 매크로: 공개 명세 [MS-OVBA](Office VBA File Format Structure)의 VBA 저장소({@code VBA/dir}, {@code VBA/_VBA_PROJECT}, 모듈
 * 스트림)를 문서 안에 둔다. 모듈의 내용은 아무 일도 하지 않는 빈 {@code Sub}이다.
 * <li>암호 걸린 XLS: Apache POI의 HSSF가 암호(RC4 CryptoAPI)를 걸어 쓴다.
 * <li>암호 걸린 DOC: POI는 빈 워드 문서를 새로 만들지 못한다(HWPF는 이미 있는 문서를 읽어야 쓴다). 그래서 공개 명세 [MS-DOC] 2.5.2 FibBase의 머리에 "암호화"
 * 표시({@code fEncrypted})를 켠 {@code WordDocument} 스트림을 직접 만든다.
 * </ul>
 */
final class LegacyOfficeSamples {

    /** [MS-DOC] 2.5.2 FibBase: {@code wIdent}(워드 문서의 표시). */
    private static final int WORD_IDENT = 0xA5EC;

    /** [MS-DOC] 2.5.2 FibBase: {@code nFib}(워드 97 이후). */
    private static final int WORD_NFIB = 0x00C1;

    /** [MS-DOC] 2.5.2 FibBase의 비트 필드 {@code fWhichTblStm}(표 스트림이 {@code 1Table}). */
    private static final int FIB_WHICH_TABLE_STREAM = 0x0200;

    /** [MS-DOC] 2.5.2 FibBase의 비트 필드 {@code fEncrypted}. */
    private static final int FIB_ENCRYPTED = 0x0100;

    private static final String MODULE = "Module1";

    private LegacyOfficeSamples() {
    }

    /** 문서의 종류마다 본문 스트림과 VBA를 두는 저장소의 이름 ([MS-OVBA] 2.2, 워드·파워포인트는 {@code Macros}, 엑셀은 {@code _VBA_PROJECT_CUR}). */
    enum Kind {
        DOC("WordDocument", "Macros"), XLS("Workbook", "_VBA_PROJECT_CUR"), PPT("PowerPoint Document", "Macros");

        private final String mainStream;

        private final String vbaStorage;

        Kind(String mainStream, String vbaStorage) {
            this.mainStream = mainStream;
            this.vbaStorage = vbaStorage;
        }
    }

    /** 매크로 없는 OLE2 문서(본문 스트림만). */
    static byte[] withoutMacro(Kind kind) throws IOException {
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.createDocument(new ByteArrayInputStream(new byte[512]), kind.mainStream);
            return write(fs);
        }
    }

    /** 아무 일도 하지 않는 VBA 모듈 하나가 든 OLE2 문서. */
    static byte[] withVbaMacro(Kind kind) throws IOException {
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.createDocument(new ByteArrayInputStream(new byte[512]), kind.mainStream);
            DirectoryEntry project = fs.getRoot()
                    .createDirectory(kind.vbaStorage);
            project.createDocument("PROJECT",
                    new ByteArrayInputStream(ascii("ID=\"{00000000-0000-0000-0000-000000000000}\"\r\n"
                            + "Module=" + MODULE + "\r\nName=\"Project\"\r\n")));
            DirectoryEntry vba = project.createDirectory("VBA");
            // [MS-OVBA] 2.3.4.1 _VBA_PROJECT: Reserved1 0x61CC, Version 0xFFFF, Reserved2 0x00, Reserved3 (성능 캐시 없음)
            vba.createDocument("_VBA_PROJECT",
                    new ByteArrayInputStream(new byte[]{(byte) 0xCC, 0x61, (byte) 0xFF, (byte) 0xFF, 0, 0, 0}));
            vba.createDocument("dir", new ByteArrayInputStream(compress(dirStream())));
            vba.createDocument(MODULE, new ByteArrayInputStream(
                    compress(ascii("Attribute VB_Name = \"" + MODULE + "\"\r\nSub Harmless()\r\nEnd Sub\r\n"))));
            return write(fs);
        }
    }

    /** POI가 암호를 걸어 쓴 XLS. */
    static byte[] encryptedXls() throws IOException {
        Biff8EncryptionKey.setCurrentUserPassword("kasl-test");
        try (HSSFWorkbook workbook = new HSSFWorkbook()) {
            workbook.createSheet("sheet")
                    .createRow(0)
                    .createCell(0)
                    .setCellValue("encrypted");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            workbook.write(bytes);
            return bytes.toByteArray();
        } finally {
            Biff8EncryptionKey.setCurrentUserPassword(null);
        }
    }

    /**
     * FibBase의 암호화 표시를 켜거나 끈 최소 DOC.
     *
     * @param encrypted
     *            암호화 표시를 켤지
     */
    static byte[] doc(boolean encrypted) throws IOException {
        byte[] fib = new byte[4096];
        ByteBuffer buffer = ByteBuffer.wrap(fib)
                .order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort(0x00, (short) WORD_IDENT);
        buffer.putShort(0x02, (short) WORD_NFIB);
        buffer.putShort(0x0A, (short) (FIB_WHICH_TABLE_STREAM | (encrypted ? FIB_ENCRYPTED : 0)));
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            fs.createDocument(new ByteArrayInputStream(fib), "WordDocument");
            fs.createDocument(new ByteArrayInputStream(new byte[4096]), "1Table");
            return write(fs);
        }
    }

    private static byte[] write(POIFSFileSystem fs) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        fs.writeFilesystem(bytes);
        return bytes.toByteArray();
    }

    /**
     * [MS-OVBA] 2.3.4.2 dir 스트림: 프로젝트 정보, 참조 없음, 모듈 하나.
     */
    private static byte[] dirStream() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        record(out, 0x0001, int32(1)); // PROJECTSYSKIND: Win32
        record(out, 0x0002, int32(0x0409)); // PROJECTLCID
        record(out, 0x0014, int32(0x0409)); // PROJECTLCIDINVOKE
        record(out, 0x0003, int16(1252)); // PROJECTCODEPAGE
        record(out, 0x0004, ascii("Project")); // PROJECTNAME
        record(out, 0x0005, new byte[0]); // PROJECTDOCSTRING
        record(out, 0x0040, new byte[0]);
        record(out, 0x0006, new byte[0]); // PROJECTHELPFILEPATH
        record(out, 0x003D, new byte[0]);
        record(out, 0x0007, int32(0)); // PROJECTHELPCONTEXT
        record(out, 0x0008, int32(0)); // PROJECTLIBFLAGS
        writeInt16(out, 0x0009); // PROJECTVERSION: Reserved(4), 주 버전, 부 버전
        writeInt32(out, 4);
        writeInt32(out, 1);
        writeInt16(out, 0);
        record(out, 0x000C, new byte[0]); // PROJECTCONSTANTS
        record(out, 0x003C, new byte[0]);
        record(out, 0x000F, int16(1)); // PROJECTMODULES: 모듈 수
        record(out, 0x0013, int16(0xFFFF)); // PROJECTCOOKIE
        record(out, 0x0019, ascii(MODULE)); // MODULENAME
        record(out, 0x0047, MODULE.getBytes(StandardCharsets.UTF_16LE)); // MODULENAMEUNICODE
        record(out, 0x001A, ascii(MODULE)); // MODULESTREAMNAME
        record(out, 0x0032, MODULE.getBytes(StandardCharsets.UTF_16LE));
        record(out, 0x001C, new byte[0]); // MODULEDOCSTRING
        record(out, 0x0048, new byte[0]);
        record(out, 0x0031, int32(0)); // MODULEOFFSET: 소스가 스트림 처음부터
        record(out, 0x001E, int32(0)); // MODULEHELPCONTEXT
        record(out, 0x002C, int16(0xFFFF)); // MODULECOOKIE
        record(out, 0x0021, new byte[0]); // MODULETYPE: 표준 모듈
        record(out, 0x002B, new byte[0]); // 모듈의 끝
        record(out, 0x0010, new byte[0]); // dir 스트림의 끝
        return out.toByteArray();
    }

    /**
     * [MS-OVBA] 2.4.1 압축: 모든 바이트를 리터럴로 적는다(압축하지 않은 토큰만 쓴 압축 컨테이너). 조각은 풀었을 때 4096바이트까지다.
     */
    private static byte[] compress(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x01);
        for (int start = 0; start < data.length; start += 4096) {
            int end = Math.min(data.length, start + 4096);
            ByteArrayOutputStream chunk = new ByteArrayOutputStream();
            for (int index = start; index < end; index += 8) {
                chunk.write(0x00); // 뒤의 토큰 8개가 모두 리터럴
                chunk.write(data, index, Math.min(8, end - index));
            }
            byte[] body = chunk.toByteArray();
            // 조각 머리: 크기(머리 포함) - 3, 표시 0b011, 압축 표시 1
            int header = (body.length + 2 - 3) | 0xB000;
            writeInt16(out, header);
            out.writeBytes(body);
        }
        return out.toByteArray();
    }

    private static void record(ByteArrayOutputStream out, int id, byte[] data) {
        writeInt16(out, id);
        writeInt32(out, data.length);
        out.writeBytes(data);
    }

    private static void writeInt16(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >>> 8) & 0xFF);
    }

    private static void writeInt32(ByteArrayOutputStream out, int value) {
        writeInt16(out, value & 0xFFFF);
        writeInt16(out, value >>> 16);
    }

    private static byte[] int16(int value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt16(out, value);
        return out.toByteArray();
    }

    private static byte[] int32(int value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeInt32(out, value);
        return out.toByteArray();
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }
}
