/**
 * 파일과 미디어: 저장({@code FileStore}), 업로드 검사({@code MalwareScanner}), 생애주기와 연결({@code StoredFiles}), 공개 상태, media 주소와 서명된
 * 임시 주소({@code MediaUrls}), 캐시 퍼지({@code CachePurger}), 격리({@code FileQuarantine}).
 *
 * <p>
 * 사이트 테이블은 파일을 직접 참조하지 않고 {@code StoredFiles.link(owner, role, fileIds)}로만 연결한다.
 */
@NullMarked
package dev.isaacwell.kasl.files;

import org.jspecify.annotations.NullMarked;
