package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiEditTarget;
import dev.isaacwell.kasl.ai.AiGateway;
import dev.isaacwell.kasl.ai.AiImage;
import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.ai.AiRequest;
import dev.isaacwell.kasl.ai.AiResult;
import dev.isaacwell.kasl.ai.internal.AiDtos.AiAltTextView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 대체 텍스트 제안. 이미지를 공급자에 보내 후보를 받는다. <b>저장하지 않는다</b>: 관리자가 확인하고 고쳐서 본문 저장 요청에 넣는다(KWCAG 5.1.1의 책임은 사람). 확신이 없다는 답이면 화면이
 * "설명 요청"을 권한다.
 *
 * <p>
 * 사진 속 얼굴·문서는 개인정보 검사로 거를 수 없다. 그래서 ① 사이트 설정({@code kasl.ai.alt-text.images}, 기본 꺼짐)으로 켠 사이트에서만 보내고 ② 누를 때마다 사람이 "이
 * 이미지가 AI 공급자에게 전송됩니다"를 확인해야 하며(확인 표시가 없는 요청은 서버가 거부한다) ③ 그 이미지를 쓰는 글을 편집할 권한이 있는 사람만 부른다.
 */
public class AltTexts {

    private static final String NO_CONTEXT = "(없음)";

    private final AiGateway gateway;

    private final StoredFileOperations files;

    private final FileAccess fileAccess;

    private final FileStore store;

    private final AiProperties properties;

    public AltTexts(AiGateway gateway, StoredFileOperations files, FileAccess fileAccess, FileStore store,
            AiProperties properties) {
        this.gateway = gateway;
        this.files = files;
        this.fileAccess = fileAccess;
        this.store = store;
        this.properties = properties;
    }

    /**
     * 그 이미지의 대체 텍스트 후보.
     *
     * @param context
     *            이미지가 쓰일 글의 정보(제목 등). 개인정보 규칙이 적용된다
     * @param target
     *            이미지를 쓰는 편집 화면의 글
     * @param imageSendConfirmed
     *            이미지를 공급자에 보낸다는 것을 이번에 확인했다
     */
    public AiAltTextView suggest(AdminPrincipal admin, String fileId, @Nullable String context,
            boolean personalDataConfirmed, @Nullable AiEditTarget target, boolean imageSendConfirmed) {
        if (!imageSendConfirmed) {
            throw InvalidInputException.of("imageSendConfirmed", "kasl.ai.error.image-confirm");
        }
        if (target == null) {
            throw InvalidInputException.of("target", "kasl.ai.error.target.required");
        }
        if (!target.allows(admin)) {
            throw new ForbiddenException();
        }
        // 볼 수 없는 파일은 없는 파일과 같게 답한다(있는지 알려 주지 않는다).
        StoredFile file = fileAccess.findViewable(admin, fileId)
                .filter(found -> found.kind() == FileKind.IMAGE && !found.quarantined())
                .orElseThrow(() -> InvalidInputException.of("fileId", "kasl.files.error.unknown-file"));
        AiImage image = load(file);
        AiResult result = gateway.run(AiRequest.builder(AiFeature.TASK_ALT_TEXT, admin)
                .input("context", context == null || context.isBlank() ? NO_CONTEXT : context)
                .image(image)
                .target(target)
                .personalDataConfirmed(personalDataConfirmed)
                .build());
        Map<String, Object> data = result.data() == null ? Map.of() : result.data();
        return new AiAltTextView(fileId, limit(text(data, "alt"), ImageDescriptionRequest.MAX_ALT), limit(text(data,
                "longDescription"), ImageDescriptionRequest.MAX_LONG_DESCRIPTION), text(data, "imageText"), Boolean.TRUE
                        .equals(data.get("uncertain")),
                true, result.provider(), result.model());
    }

    /** 한도 안에서 가장 큰 것을 고른다: 사본(폭이 넓은 것부터)과 보관본. 앱은 이미지를 줄이지 않는다. */
    private AiImage load(StoredFile file) {
        long max = properties.imageMaxSize()
                .toBytes();
        List<Candidate> candidates = new ArrayList<>();
        candidates.add(new Candidate(file.storageKey(), file.contentType(), file.width() == null ? 0 : file.width(),
                file.sizeBytes()));
        for (FileVariant variant : files.variants(file.id())) {
            candidates.add(new Candidate(variant.storageKey(), mediaType(variant.storageKey()), variant.width(),
                    variant.sizeBytes()));
        }
        Candidate chosen = candidates.stream()
                .filter(candidate -> candidate.mediaType() != null && candidate.sizeBytes() <= max)
                .max(Comparator.comparingInt(Candidate::width))
                .orElseThrow(() -> InvalidInputException.of("fileId", "kasl.ai.error.image-too-large"));
        try (InputStream input = store.open(chosen.storageKey())) {
            byte[] bytes = input.readNBytes((int) max + 1);
            if (bytes.length > max) {
                throw InvalidInputException.of("fileId", "kasl.ai.error.image-too-large");
            }
            return AiImage.of(String.valueOf(chosen.mediaType()), bytes);
        } catch (IOException e) {
            throw new UncheckedIOException("이미지를 읽을 수 없습니다: " + file.id(), e);
        }
    }

    private static @Nullable String mediaType(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.equals("image/jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".png") || lower.equals("image/png")) {
            return "image/png";
        }
        if (lower.endsWith(".webp") || lower.equals("image/webp")) {
            return "image/webp";
        }
        return null;
    }

    private static String text(Map<String, Object> data, String name) {
        return data.get(name) instanceof String value ? value.strip() : "";
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Candidate(String storageKey, @Nullable String mediaType, int width, long sizeBytes) {

        Candidate {
            mediaType = mediaType == null ? null : AltTexts.mediaType(mediaType);
        }
    }
}
