import type { EditorDocument } from './types.ts';

/**
 * 작성 중인 본문의 탭 저장소(`sessionStorage`) 자동 저장 (ATAG A.3.2.1).
 *
 * - 탭을 닫으면 브라우저가 지운다. 공용 PC에 본문(개인정보가 들 수 있다)이 남지 않게 `localStorage`와 서버 임시본은 쓰지 않는다.
 * - 키는 사이트(주소의 호스트), 관리자 id, 화면과 글 번호(관리자 화면의 경로와 쿼리. 예: `/notices/12`, 새 글은 `/notices/new`,
 *   언어판은 `/example-page?locale=en`)다. 본문 칸을 놓을 때의 주소이고, 그 뒤 화면을 옮겨도 바뀌지 않는다. 다른 관리자나 다른 글의 작성분과 섞이지 않는다.
 * - 세션이 끝나도(만료, 서버의 401, 다른 탭의 로그아웃) 지우지 않는다: 다시 로그인한 뒤 복구하려는 것이다. 그래서 세션 동안만
 *   두는 값의 앞부분(`ADMIN_SESSION_STORAGE_PREFIX`)과 다른 앞부분을 쓴다. 로그아웃하면 그 관리자의 작성분을 지운다.
 */
export const DRAFT_STORAGE_PREFIX = 'kasl-admin-draft:';

/** 작성분의 주인: 관리자의 글이면 `prefix`를 주지 않는다. 회원의 글은 관리자의 작성분과 다른 앞부분을 쓴다(`MEMBER_DRAFT_PREFIX`) */
export interface DraftOwner {
  id: string;
  prefix?: string;
}

/** 입력을 멈춘 뒤 이만큼 지나면 저장한다 */
export const DRAFT_SAVE_DELAY = 1000;

export interface BodyDraft extends EditorDocument {
  /** 이 작성분이 바탕으로 한 글의 버전(낙관적 잠금 값). 새 글이거나 화면이 주지 않았으면 null */
  version: number | null;
  /** 함께 보관한 제목. 제목을 넘기지 않는 화면이면 없다 */
  title?: string;
  /** 저장한 시각(Unix 밀리초) */
  savedAt: number;
}

/** 키. 관리자 id 앞뒤에 구분자를 두어 그 관리자의 작성분만 골라 지울 수 있게 한다 */
export function draftKey(
  site: string,
  adminId: string,
  screen: string,
  prefix = DRAFT_STORAGE_PREFIX,
): string {
  return `${prefix}${encodeURIComponent(site)}:${encodeURIComponent(adminId)}:${screen}`;
}

function isDraft(value: unknown): value is BodyDraft {
  if (typeof value !== 'object' || value === null) return false;
  const draft = value as Partial<Record<keyof BodyDraft, unknown>>;
  return (
    typeof draft.html === 'string' &&
    Array.isArray(draft.images) &&
    (draft.version === null || typeof draft.version === 'number') &&
    (draft.title === undefined || typeof draft.title === 'string') &&
    typeof draft.savedAt === 'number'
  );
}

export function readDraft(key: string): BodyDraft | null {
  try {
    const raw = sessionStorage.getItem(key);
    if (raw === null) return null;
    const parsed: unknown = JSON.parse(raw);
    return isDraft(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function writeDraft(key: string, draft: BodyDraft): void {
  try {
    sessionStorage.setItem(key, JSON.stringify(draft));
  } catch {
    // 저장소를 쓸 수 없거나 가득 찼다. 자동 저장은 돕는 기능이라 편집은 그대로 이어 간다
  }
}

export function removeDraft(key: string): void {
  try {
    sessionStorage.removeItem(key);
  } catch {
    // 저장소를 쓸 수 없으면 지울 것도 없다
  }
}

/** 화면에 놓인 본문 칸. 세션이 끝날 때 바로 저장하고, 로그아웃할 때 더 쓰지 않게 멈춘다 */
interface DraftField {
  /** 지금의 키. 로그인하지 않았으면 null */
  key: () => string | null;
  /** 기다리던 저장을 바로 한다 */
  flush: () => void;
  /** 기다리던 저장을 버리고 더는 저장하지 않는다 */
  stop: () => void;
  /** 화면에서 빠질 때 작성분을 남길지. 복구를 묻는 중이면(아직 고르지 않았다) 남긴다 */
  keep: () => boolean;
}

const fields = new Set<DraftField>();
/** 세션이 끝나 로그인 화면으로 가는 중인지. 참이면 칸이 화면에서 빠져도 작성분을 남긴다 */
let keepOnUnmount = false;

/** 본문 칸이 화면에 놓일 때 부른다. 돌려준 함수는 칸이 빠질 때 부른다 */
export function registerDraftField(field: DraftField): () => void {
  fields.add(field);
  return () => {
    fields.delete(field);
    field.flush();
    // 화면 안의 이동으로 칸이 빠졌으면(저장하지 않고 떠나기를 고름) 나가기 확인의 "입력한 내용이 사라집니다"대로 지운다.
    // 같은 키의 칸이 곧 다시 놓이면(개발 모드의 두 번 그리기) 지우지 않는다
    const key = field.key();
    if (keepOnUnmount || key === null || field.keep()) return;
    setTimeout(() => {
      if (keepOnUnmount) return;
      for (const other of fields) if (other.key() === key) return;
      removeDraft(key);
    }, 0);
  };
}

/**
 * 세션이 끝났다(만료, 서버의 401, 다른 탭의 로그아웃, 로그인 화면으로 감). 기다리던 저장을 바로 하고, 로그인 화면으로 가며
 * 칸이 빠져도 작성분을 남긴다. 다시 로그인하면 `resumeDrafts`로 되돌린다
 */
export function flushDraftsForSessionEnd(): void {
  keepOnUnmount = true;
  for (const field of fields) field.flush();
}

/** 로그인했다. 칸이 화면에서 빠지면 다시 작성분을 지운다 */
export function resumeDrafts(): void {
  keepOnUnmount = false;
}

/** 로그아웃: 그 관리자의 작성분을 모두 지우고, 화면의 칸이 더 저장하지 않게 멈춘다 */
export function clearDraftsOf(adminId: string): void {
  for (const field of fields) field.stop();
  const marker = `:${encodeURIComponent(adminId)}:`;
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key === null || !key.startsWith(DRAFT_STORAGE_PREFIX)) continue;
      // 사이트 부분은 인코딩해 ':'가 없으므로 첫 ':' 뒤가 관리자 id다
      const rest = key.slice(DRAFT_STORAGE_PREFIX.length);
      if (rest.slice(rest.indexOf(':')).startsWith(marker)) sessionStorage.removeItem(key);
    }
  } catch {
    // 저장소를 쓸 수 없으면 지울 것도 없다
  }
}
