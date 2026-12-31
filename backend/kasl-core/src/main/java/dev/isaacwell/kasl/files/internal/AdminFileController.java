package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.DocumentRule;
import dev.isaacwell.kasl.files.DocumentType;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 파일의 관리자 API: 문서 올리기, 상태 보기, 미리보기용 서명 주소, 임시 파일 지우기.
 *
 * <p>
 * 파일은 특정 메뉴의 것이 아니므로 권한 선언은 {@code @AuthenticatedOnly}(로그인한 관리자)다. 대신 파일마다 볼 수 있는지를 {@link FileAccess}로 판단한다: 임시 파일은 올린
 * 사람만, 연결된 파일은 그 글의 메뉴를 볼 수 있는 관리자만. 볼 수 없는 파일은 없는 파일과 똑같이 404다. 올린 파일을 글에 붙이는 일은 그 글의 저장 API가 자기 메뉴 권한으로 한다.
 *
 * <p>
 * 이미지 올리기와 이미지 슬롯 정의는 {@link AdminImageController}에 있다.
 */
@RestController
public class AdminFileController {

    /** 문서를 올리는 주소. */
    public static final String DOCUMENTS_PATH = "/api/admin/files/documents";

    /** 문서를 받는 자리마다의 규칙을 받는 주소. */
    public static final String DOCUMENT_RULES_PATH = "/api/admin/document-rules";

    /** 파일 하나의 주소. */
    public static final String FILE_PATH = "/api/admin/files/{id}";

    /** 미리보기용 서명 주소를 받는 주소. */
    public static final String PREVIEW_URL_PATH = "/api/admin/files/{id}/preview-url";

    private final FileUploads uploads;

    private final StoredFileOperations files;

    private final FileAccess access;

    private final MediaUrls mediaUrls;

    private final DocumentRules rules;

    /**
     * @param uploads
     *            올리기
     * @param files
     *            파일 서비스
     * @param access
     *            볼 수 있는지 판단
     * @param mediaUrls
     *            주소 만들기
     * @param rules
     *            자리마다 받을 문서의 형식과 크기
     */
    public AdminFileController(FileUploads uploads, StoredFileOperations files, FileAccess access,
            MediaUrls mediaUrls, DocumentRules rules) {
        this.uploads = uploads;
        this.files = files;
        this.access = access;
        this.mediaUrls = mediaUrls;
        this.rules = rules;
    }

    /**
     * 문서 첨부를 올린다(멀티파트, 필드 이름 {@code file}). 악성프로그램 검사를 통과해야 저장된다. 올린 파일은 임시 상태이고 글에 붙이지 않으면 24시간 뒤에 지워진다.
     *
     * @param ownerType
     *            붙일 글의 종류. {@code role}과 함께 주면 그 자리의 규칙({@link DocumentRule})으로 받고, 그 메뉴의 등록이나 수정 권한이 있어야 한다
     * @param role
     *            글 안에서의 자리
     */
    @PostMapping(path = DOCUMENTS_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuthenticatedOnly
    ResponseEntity<UploadedDocument> uploadDocument(@CurrentAdmin AdminPrincipal admin,
            @RequestParam("file") MultipartFile file, @RequestParam(required = false) @Nullable String ownerType,
            @RequestParam(required = false) @Nullable String role) {
        FileUploads.Upload upload = FileUploads.Upload.of(file, admin.id());
        StoredFile stored;
        if (ownerType == null && role == null) {
            stored = uploads.uploadDocument(upload);
        } else if (ownerType == null || role == null) {
            throw InvalidInputException.of(ownerType == null ? "ownerType" : "role",
                    "kasl.files.error.unknown-document-rule");
        } else {
            if (!access.canUploadTo(admin, ownerType)) {
                throw new ForbiddenException();
            }
            stored = uploads.uploadDocument(upload, ownerType, role);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new UploadedDocument(stored.id(), stored.originalName(), stored.sizeBytes()));
    }

    /**
     * 문서를 받는 자리마다의 규칙. 화면의 첨부 칸이 받을 형식과 크기를 안내하는 데 쓴다.
     */
    @GetMapping(DOCUMENT_RULES_PATH)
    @AuthenticatedOnly
    DocumentRulesView documentRules() {
        return new DocumentRulesView(rules.all()
                .entrySet()
                .stream()
                .map(rule -> new DocumentRuleView(rule.getKey()
                        .ownerType(),
                        rule.getKey()
                                .role(),
                        rule.getValue()
                                .types()
                                .stream()
                                .map(DocumentType::extension)
                                .toList(),
                        rule.getValue()
                                .maxBytes()))
                .sorted(Comparator.comparing(DocumentRuleView::ownerType)
                        .thenComparing(DocumentRuleView::role))
                .toList());
    }

    /**
     * 파일의 상태. 화면은 상태를 썸네일이 아니라 글자로 보여 준다.
     *
     * @param ownerType
     *            지금 편집 중인 글의 종류. 주면 "다른 글에서도 사용 중"을 이 글이 아닌 연결이 있는지로 판단한다
     * @param ownerId
     *            지금 편집 중인 글의 id
     */
    @GetMapping(FILE_PATH)
    @AuthenticatedOnly
    FileView get(@CurrentAdmin AdminPrincipal admin, @PathVariable String id,
            @RequestParam(required = false) @Nullable String ownerType,
            @RequestParam(required = false) @Nullable Long ownerId) {
        StoredFile file = access.findViewable(admin, id)
                .orElseThrow(NotFoundException::new);
        List<FileLink> usages = files.usages(id);
        Owner editing = ownerType != null && ownerId != null && ownerType.matches("[a-z][a-z0-9-]{0,49}")
                ? Owner.of(ownerType, ownerId)
                : null;
        long owners = usages.stream()
                .map(FileLink::owner)
                .distinct()
                .count();
        boolean usedElsewhere = editing == null
                ? owners > 1
                : usages.stream()
                        .anyMatch(usage -> !usage.owner()
                                .equals(editing));
        List<String> statuses = new ArrayList<>();
        if (file.quarantined()) {
            statuses.add("quarantined");
        }
        if (file.visibility() == FileVisibility.PRIVATE) {
            statuses.add("private");
        }
        if (usages.stream()
                .anyMatch(usage -> usage.altState() == AltState.REQUESTED)) {
            statuses.add("altRequested");
        }
        if (usedElsewhere) {
            statuses.add("usedElsewhere");
        }
        return new FileView(file.id(), file.kind(), file.originalName(), file.contentType(), file.sizeBytes(),
                file.width(), file.height(), statuses, usages.isEmpty(), (int) owners, file.createdAt());
    }

    /**
     * 미리보기용 서명된 임시 주소(10분). 비공개 파일도 이 주소로 받을 수 있다. 화면은 만료 전에 다시 받는다. 에디터의 이미지 노드({@code getImageSource})도 이 값을 쓴다.
     *
     * @param width
     *            이미지를 보여 줄 폭(px). 주면 그 폭 이상인 가장 작은 사본의 주소를 준다(목록의 작은 미리보기). 없으면 보관본이다. 문서에는 뜻이 없다
     * @throws ConflictException
     *             격리된 파일일 때. 격리된 파일은 서명이 있어도 받을 수 없다
     */
    @GetMapping(PREVIEW_URL_PATH)
    @AuthenticatedOnly
    PreviewUrl previewUrl(@CurrentAdmin AdminPrincipal admin, @PathVariable String id,
            @RequestParam(required = false) @Nullable Integer width) {
        StoredFile file = access.findViewable(admin, id)
                .orElseThrow(NotFoundException::new);
        if (file.quarantined()) {
            throw new ConflictException("kasl.files.error.quarantined");
        }
        String key = file.kind() == FileKind.IMAGE && width != null && width > 0
                ? StoredImages.previewKey(file, files.variants(id), width)
                : file.storageKey();
        SignedUrl signed = mediaUrls.signedUrl(key);
        return new PreviewUrl(signed.url(), signed.expiresAt(), file.originalName(), file.width(), file.height(),
                file.sizeBytes());
    }

    /**
     * 아직 글에 붙이지 않은 임시 파일을 지운다(올린 것을 취소). 글에 붙인 파일은 409다: 글에서 빼면 지워진다.
     */
    @DeleteMapping(FILE_PATH)
    @AuthenticatedOnly
    ResponseEntity<Void> delete(@CurrentAdmin AdminPrincipal admin, @PathVariable String id) {
        StoredFile file = access.findViewable(admin, id)
                .orElseThrow(NotFoundException::new);
        files.deleteTemporary(file.id());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 문서를 받는 자리마다의 규칙.
     *
     * @param rules
     *            규칙을 등록한 자리
     */
    public record DocumentRulesView(List<DocumentRuleView> rules) {
    }

    /**
     * 자리 하나의 규칙.
     *
     * @param ownerType
     *            글의 종류
     * @param role
     *            글 안에서의 자리
     * @param extensions
     *            받을 확장자(소문자, 점 없음)
     * @param maxBytes
     *            크기 한도(바이트)
     */
    public record DocumentRuleView(String ownerType, String role, List<String> extensions, long maxBytes) {
    }

    /**
     * 올린 문서. 프론트 업로드 부품의 {@code UploadedDocument}와 같은 모양이다.
     *
     * @param fileId
     *            파일 id
     * @param name
     *            파일 이름
     * @param sizeBytes
     *            크기
     */
    public record UploadedDocument(String fileId, String name, long sizeBytes) {
    }

    /**
     * 파일의 상태.
     *
     * @param fileId
     *            파일 id
     * @param kind
     *            종류
     * @param name
     *            올릴 때의 파일 이름
     * @param contentType
     *            내용 형식
     * @param sizeBytes
     *            크기
     * @param width
     *            이미지의 가로(px)
     * @param height
     *            이미지의 세로(px)
     * @param statuses
     *            글자로 보여 줄 상태: {@code quarantined}(격리), {@code private}(비공개), {@code altRequested}(설명 요청),
     *            {@code usedElsewhere}(다른 글에서도 사용 중)
     * @param temporary
     *            아직 어느 글에도 붙이지 않았는지
     * @param ownerCount
     *            이 파일을 쓰는 글의 수
     * @param createdAt
     *            올린 시각
     */
    public record FileView(String fileId, FileKind kind, String name, String contentType, long sizeBytes,
            @Nullable Integer width, @Nullable Integer height, List<String> statuses, boolean temporary,
            int ownerCount, Instant createdAt) {
    }

    /**
     * 서명된 임시 주소.
     *
     * @param url
     *            주소. 저장하거나 로그에 남기지 않는다
     * @param expiresAt
     *            이 시각까지 통한다
     * @param name
     *            올릴 때의 파일 이름
     * @param width
     *            이미지 보관본의 가로(px). 작은 사본의 주소를 줬어도 보관본의 값이다(화면이 자리를 잡는 데 쓴다). 문서는 {@code null}
     * @param height
     *            이미지 보관본의 세로(px)
     * @param sizeBytes
     *            파일의 크기(바이트). 이미지는 작은 사본의 주소를 줬어도 보관본의 크기다(올리기 응답의 {@code sizeBytes}와 같은 값)
     */
    public record PreviewUrl(String url, Instant expiresAt, String name, @Nullable Integer width,
            @Nullable Integer height, long sizeBytes) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "PreviewUrl[url=****, expiresAt=" + expiresAt + "]";
        }
    }
}
