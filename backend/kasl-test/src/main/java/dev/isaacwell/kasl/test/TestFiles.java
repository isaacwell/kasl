package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.StoredFile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * 파일이 필요한 테스트의 도우미: 실제 업로드 경로(형식 검사, 테스트용 검사기, 임시 폴더 저장소)로 문서를 올리고 글에 연결한다. {@code @KaslIntegrationTest}에서 주입받아 쓴다.
 *
 * <pre>
 * &#64;Autowired
 * TestFiles testFiles;
 *
 * StoredFile file = testFiles.uploadAndLink(Owner.of("notice", noticeId), "attachment");
 * </pre>
 *
 * <p>
 * 저장소는 테스트마다 따로인 임시 폴더다({@code kasl.files.dir}, {@link KaslPostgresInitializer}). 소유자 종류는 앱에 {@code FileOwnerType} 빈으로
 * 등록돼 있어야 한다.
 */
public final class TestFiles {

    private final FileUploads uploads;

    private final StoredFiles files;

    private final FileStore store;

    private final AtomicInteger sequence = new AtomicInteger();

    /**
     * @param uploads
     *            올리기
     * @param files
     *            파일 서비스
     * @param store
     *            저장소
     */
    public TestFiles(FileUploads uploads, StoredFiles files, FileStore store) {
        this.uploads = uploads;
        this.files = files;
        this.store = store;
    }

    /**
     * 검사를 통과하는 작은 PDF의 내용. 부를 때마다 내용이 조금 달라 SHA-256이 겹치지 않는다.
     */
    public byte[] pdf() {
        return ("%PDF-1.7\n% kasl test document " + sequence.incrementAndGet() + "\n%%EOF\n")
                .getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * 작은 PDF 문서를 올린다(임시 상태).
     */
    public StoredFile uploadDocument() {
        return uploadDocument("문서 " + sequence.incrementAndGet() + ".pdf", pdf(), null);
    }

    /**
     * 그 관리자가 올린 것으로 작은 PDF 문서를 올린다.
     */
    public StoredFile uploadDocumentAs(long adminUserId) {
        return uploadDocument("문서 " + sequence.incrementAndGet() + ".pdf", pdf(), adminUserId);
    }

    /**
     * 이름과 내용을 정해 문서를 올린다. 받지 않는 파일이면 운영과 같이 {@code UploadRejectedException}이 난다.
     */
    public StoredFile uploadDocument(String name, byte[] content, @Nullable Long uploadedBy) {
        return uploads.uploadDocument(FileUploads.Upload.of(name, content, uploadedBy));
    }

    /**
     * 작은 JPEG 이미지(1600×900)를 {@code content} 슬롯으로 올린다(임시 상태). 테스트용 이미지 처리기가 보관본과 사본 행을 만든다.
     */
    public StoredFile uploadImage() {
        return uploadImage("사진 " + sequence.incrementAndGet() + ".jpg", TestImages.jpeg(1600, 900), "content", null,
                null);
    }

    /**
     * 이름, 내용, 슬롯을 정해 이미지를 올린다. 받지 않는 파일이면 운영과 같이 {@code UploadRejectedException}이 난다.
     *
     * @param defaultAlt
     *            올릴 때 적는 기본 설명. 있으면 새 연결이 설명된 상태로 시작한다
     */
    public StoredFile uploadImage(String name, byte[] content, String slot, @Nullable String defaultAlt,
            @Nullable Long uploadedBy) {
        return uploads.uploadImage(FileUploads.Upload.of(name, content, uploadedBy), slot,
                defaultAlt);
    }

    /**
     * 설명이 있는 이미지를 올려 공개 글의 그 자리에 연결한다. 돌려주는 파일은 공개 상태다.
     */
    public StoredFile uploadPublicImage(Owner owner, String role, String alt) {
        StoredFile file = uploadImage("사진 " + sequence.incrementAndGet() + ".jpg", TestImages.jpeg(1600, 900),
                "content", alt, null);
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        files.link(owner, role, List.of(file.id()));
        return reload(file);
    }

    /**
     * 문서를 올려 글의 그 자리에 연결한다.
     */
    public StoredFile uploadAndLink(Owner owner, String role) {
        StoredFile file = uploadDocument();
        files.link(owner, role, List.of(file.id()));
        return reload(file);
    }

    /**
     * 문서를 올려 공개 글에 연결한다. 돌려주는 파일은 공개 상태다.
     */
    public StoredFile uploadPublic(Owner owner, String role) {
        StoredFile file = uploadDocument();
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        files.link(owner, role, List.of(file.id()));
        return reload(file);
    }

    /**
     * DB의 지금 값으로 다시 읽는다.
     *
     * @throws IllegalStateException
     *             지워진 파일일 때
     */
    public StoredFile reload(StoredFile file) {
        return files.find(file.id())
                .orElseThrow(() -> new IllegalStateException("파일이 없습니다: " + file.id()));
    }

    /**
     * 저장소에 그 파일의 내용이 있는지.
     */
    public boolean stored(StoredFile file) {
        return store.exists(file.storageKey());
    }
}
