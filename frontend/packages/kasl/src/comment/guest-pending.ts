import type { CommentTargetRef, CommentView, GuestCommentState } from './api.ts';

/**
 * 쓴 탭에서만 보이는 "확인 중인 내 댓글". 승인 대기로 받은 비회원 댓글은 공개 목록에 없으므로, 쓴 사람이 그 자리에서 비밀번호로 고치거나 지울 수 있게 여기에 둔다.
 * 방금 쓴 값을 글마다 탭 저장소(`sessionStorage`)에 두어 새로 고침에는 남고 탭을 닫으면 사라진다. 비밀번호는 두지 않는다. 저장소를 못 쓰면 메모리에만
 * 둔다(부르는 쪽 상태).
 * 관리자가 숨긴 댓글과 다른 쪽에 있는 댓글은 공개 목록으로 알 수 없으므로, 목록을 받을 때마다 서버에 상태를 물어(`stateToken`) 표시를 맞춘다.
 */
export interface GuestPending {
  id: number;
  parentId: number | null;
  nickname: string;
  body: string;
  createdAt: string;
  edited: boolean;
  /** 이메일을 남겼는지. 안내에 이메일로 삭제하는 길을 적을지 정한다. 주소는 두지 않는다 */
  emailGiven: boolean;
  /** 읽은 버전(고칠 때 함께 보낸다) */
  version: number;
  /** 이 탭에 둔 시각(ms). 그 뒤에 받은 목록과 상태만 승인·삭제 여부를 가르는 데 쓴다 */
  savedAt: number;
  /** 상태만 확인하는 서버의 값. 이 값으로 댓글을 고치거나 지울 수는 없다 */
  stateToken: string;
  /** 마지막으로 확인한 상태. `PUBLISHED`·`LISTED`는 공개 목록에 있으므로 끼우지 않고 그 댓글로 가는 링크만 보인다 */
  state: GuestPendingState;
}

export type GuestPendingState = Exclude<GuestCommentState, 'DELETED' | 'UNKNOWN'>;

/** 서버에 상태를 물은 답 */
export interface GuestStatesAnswer {
  /** 물은 시각(ms). 그 뒤에 둔 댓글에는 쓰지 않는다 */
  askedAt: number;
  states: ReadonlyMap<number, GuestCommentState>;
}

/** 받은 상태를 입힌다. 지워졌거나 확인할 수 없는 댓글은 뺀다: 확인 중이라고 말할 근거가 없다 */
export function applyGuestStates(
  items: GuestPending[],
  answer: GuestStatesAnswer | undefined,
): GuestPending[] {
  if (answer === undefined) return items;
  return items.flatMap((item) => {
    const state = item.savedAt <= answer.askedAt ? answer.states.get(item.id) : undefined;
    if (state === undefined) return [item];
    return state === 'DELETED' || state === 'UNKNOWN' ? [] : [{ ...item, state }];
  });
}

const PREFIX = 'kasl.comment.pending.';

export const guestPendingKey = (target: CommentTargetRef) =>
  `${PREFIX}${target.type}:${String(target.id)}`;

function storage(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.sessionStorage;
  } catch {
    return null;
  }
}

export function loadGuestPending(key: string): GuestPending[] {
  try {
    const raw = storage()?.getItem(key);
    if (raw === null || raw === undefined) return [];
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter(isGuestPending) : [];
  } catch {
    return [];
  }
}

export function saveGuestPending(key: string, items: GuestPending[]): void {
  try {
    const store = storage();
    if (store === null) return;
    if (items.length === 0) store.removeItem(key);
    else store.setItem(key, JSON.stringify(items));
  } catch {
    // 가득 찼거나 막혔으면 메모리에만 둔다
  }
}

/** 목록에 끼울 댓글 모양. 승인 대기이거나 관리자가 숨긴 댓글이고, 본인 것이라 본문과 이름이 있다 */
export function guestPendingView(item: GuestPending): CommentView {
  return {
    id: item.id,
    parentId: item.parentId,
    author: { kind: 'GUEST', name: item.nickname },
    body: item.body,
    createdAt: item.createdAt,
    edited: item.edited,
    exposureHidden: null,
    mine: null,
    replies: [],
    replyNotice: null,
    state: item.state,
    blockBasis: null,
    version: item.version,
  };
}

function isGuestPending(value: unknown): value is GuestPending {
  if (typeof value !== 'object' || value === null) return false;
  const item = value as Record<string, unknown>;
  return (
    typeof item['id'] === 'number' &&
    (item['parentId'] === null || typeof item['parentId'] === 'number') &&
    typeof item['nickname'] === 'string' &&
    typeof item['body'] === 'string' &&
    typeof item['createdAt'] === 'string' &&
    typeof item['edited'] === 'boolean' &&
    typeof item['emailGiven'] === 'boolean' &&
    typeof item['version'] === 'number' &&
    typeof item['savedAt'] === 'number' &&
    typeof item['stateToken'] === 'string' &&
    typeof item['state'] === 'string'
  );
}
