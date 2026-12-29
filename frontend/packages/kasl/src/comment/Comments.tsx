import { PAGINATION_ARROWS } from '../ui/pagination.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type CSSProperties,
  type ReactNode,
  type RefObject,
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { Link, NavigationType, useLocation, useNavigate, useNavigationType } from 'react-router';
import { type ApiClient, api as defaultClient } from '../api/client.ts';
import { hasProblemCode, isApiError, isClientError } from '../api/errors.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { apiKey } from '../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import {
  CONCEALED_NOTICE,
  type Concealment,
  concealedProps,
  useConcealedFocus,
  useConcealmentNotice,
} from '../headless/a11y/concealment.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { useForm } from '../headless/form.ts';
import { useReportUnsaved } from '../headless/unsaved.tsx';
import { Pagination } from '../headless/Pagination.tsx';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ReportDialog } from '../moderation/ReportDialog.tsx';
import { IllegalFilmingNotice } from '../moderation/ReportForm.tsx';
import { TextRow } from '../moderation/parts.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { setMemberHint, useMemberHint } from '../site/member-hint.ts';
import {
  isTermsAgreementRequired,
  setMemberTermsUnagreed,
  useMemberTermsUnagreed,
  useUnagreedMemberId,
} from '../site/member-terms.ts';
import {
  type CommentApi,
  type CommentPage,
  type CommentPolicy,
  type CommentReceipt,
  type CommentTargetRef,
  type CommentTargets,
  type CommentView,
  type OwnComment,
  COMMENT_GUEST_STATES_URL,
  COMMENT_TARGETS_URL,
  MEMBER_COMMENTS_PENDING_URL,
  MEMBER_COMMENTS_URL,
  PRIVACY_REQUEST_PATH,
  commentsUrl,
  createCommentApi,
  memberCommentsUrl,
} from './api.ts';
import {
  BodyField,
  PersonalDataWarning,
  type WriteDraft,
  type WriteResume,
  WriteForm,
  useLostSession,
  usePersonalDataCheck,
} from './CommentForm.tsx';
import {
  type GuestPending,
  type GuestStatesAnswer,
  applyGuestStates,
  guestPendingKey,
  guestPendingView,
  loadGuestPending,
  saveGuestPending,
} from './guest-pending.ts';
import { type DiscardGuard, type DraftPlace, useDiscardGuard, useDraft } from './discard.ts';
import { DeleteDialog } from './DeleteDialog.tsx';
import type { GuestContact, WrittenValues } from './GuestDialog.tsx';
import { ExposureHiddenNote } from './ExposureHiddenNote.tsx';
import { legalBlockBasis } from './legal-block.ts';
import {
  CONCEALED_KEYS,
  type ConcealReason,
  ConcealedNotice,
  LoginLink,
  SignedOutNotice,
  TermsLink,
} from './login-link.tsx';
import { useCommentT } from './messages/index.ts';
import {
  BodyText,
  type CommentClassNames,
  NamedText,
  PasswordField,
  SubmitButton,
  describeCommentFailure,
  lengthOf,
} from './parts.tsx';

export interface CommentsProps {
  /** 댓글을 다는 글: 종류(백엔드 `CommentTarget`)와 id */
  target: CommentTargetRef;
  classNames?: CommentClassNames;
  client?: ApiClient;
}

type Translate = ReturnType<typeof useCommentT>;

/** 작성자 이름이 든 동작 문구 */
type NamedKey =
  | 'kasl.comment.action.reply'
  | 'kasl.comment.action.edit'
  | 'kasl.comment.action.delete'
  | 'kasl.comment.action.report'
  | 'kasl.comment.action.noticeOff'
  | 'kasl.comment.action.noticeOn';

/** 댓글 제목 아래에 보이는 고치기·지우기 결과(낭독기에는 따로 알린다) */
interface ChangeResult {
  text: string;
  tone: 'success' | 'info' | 'danger';
}

/** 주소의 조각이 가리키는 댓글(`#comment-12`) */
interface LinkedComment {
  /** 이동 하나를 대표하는 값(`location.key`). 이동마다 한 번만 옮긴다 */
  key: string;
  /** 가리키는 댓글. 가리키지 않거나 이미 다른 쪽으로 옮겼으면 null */
  id: number | null;
  /** 목록에서 찾았는지. 아직 목록을 받지 못했으면 null */
  found: boolean | null;
}

/** 한 번에 상태를 묻는 댓글의 수(서버의 상한) */
const GUEST_STATES_MAX = 50;

const COMMENT_HASH = /^#comment-(\d{1,15})$/;

function linkedCommentId(hash: string): number | null {
  const id = COMMENT_HASH.exec(hash)?.[1];
  return id === undefined ? null : Number(id);
}

/** 열려 있는 펼침 폼 하나(한 번에 하나만 연다) */
type OpenForm =
  | { kind: 'reply'; id: number; held: HeldComment | null }
  | { kind: 'edit'; id: number; held: HeldComment | null }
  | { kind: 'delete'; id: number };

/** 펼침 폼(답글·고치기·지우기)의 자리. 가린 비회원 댓글을 연 폼은 따로 열고 닫으므로 저마다 자리가 있다 */
const OPEN_PLACE = 'open';

/**
 * 목록과, 목록을 그리지 않는 자리에 남긴 폼이 함께 쓰는 key. `section`의 바로 아래에 같은 key와 같은 구조(`ol > li`)로 두어야 같은 폼으로
 * 남아 쓴 글과 초점을 지킨다
 */
const LIST_KEY = 'list';

/**
 * 신고하는 댓글. 신고 대화상자는 댓글이 아니라 목록이 그린다: 신고하는 사이 그 댓글이 가려져 자리만 남아도 적던 신고서를 지킨다.
 * 펼침 폼과 따로 두어, 답글을 쓰다가 신고해도 답글 폼이 닫히지 않는다
 */
interface Reporting {
  id: number;
  name: string;
}

/**
 * 고치기·답글 폼을 연 댓글의 사본과 목록 안의 자리. 쓰는 사이 그 댓글이 공개 목록에서 빠져도(다른 창에서 먼저 고쳐 승인 대기가 됨, 관리자가
 * 처리함) 그 자리에 그대로 그려 폼과 쓴 글을 지킨다
 */
interface HeldComment {
  comment: CommentView;
  /** 원 댓글(원 댓글을 고치면 자기 자신). 답글의 원 댓글까지 빠졌으면 함께 되살린다 */
  root: CommentView;
  rootIndex: number;
  /** 답글이면 원 댓글 안의 차례. 원 댓글이면 null */
  replyIndex: number | null;
  /** 어느 글의 댓글인지(`guestPendingKey`). 다른 글로 옮기면 쓰지 않는다 */
  target: string;
}

/** 작성자가 비밀번호로 연 가린 비회원 댓글. 펼침 폼과 따로 열리고 여럿을 함께 열 수 있다 */
interface OpenedHidden {
  held: HeldComment;
  policy: CommentPolicy;
  /** 고친 내용이 있는지. 있으면 목록을 그리지 않게 되어도 폼을 남긴다 */
  changed: boolean;
}

/**
 * 댓글 (`docs/recipes/post.md` "댓글"). 기능의 상세 화면이 본문 뒤에 하나 둔다: `<Comments target={{ type: 'notice', id }} />`.
 * 댓글을 받지 않는 글이면(규칙의 `audience`가 `OFF`) 아무것도 그리지 않는다. 없거나 볼 수 없는 글(404)도 같다. 첫 HTML에는 들어가지 않는다(첫 HTML 캐시가 댓글로 깨지지 않고 사용자 글이 색인에 섞이지 않는다).
 * 회원만 보는 글인지는 백엔드가 알려 준다(`GET /api/public/comments/targets`, 첫 HTML에 실린다. 콘텐츠 종류나 신고 대상의 공개 범위):
 * 그 종류면 회원 영역의 API만 부르고, 로그인하지 않았으면 로그인 안내만 그린다. 사이트가 화면에 공개 범위를 따로 적지 않는다.
 *
 * - 구조: `section > h2 + ol > li > article`, 답글은 그 `li` 안의 `ol`(한 단계). 작성자 종류는 글자 배지로, 시각은 `<time>`과 글자로.
 * - 쪽을 바꾸면 댓글 제목으로 초점이 가고 쪽 번호를 알린다. "더 보기" 무한 목록은 쓰지 않는다.
 * - [답글]은 그 댓글 바로 뒤에 폼을 펼치고 본문 칸으로 초점을 옮긴다. 취소나 Esc로 닫으면 [답글]로 돌아간다.
 * - 답글·고치기 폼을 닫는 일(취소, Esc, 다른 폼 열기, 쪽 이동)은 쓰던 내용이 있으면 먼저 묻는다(`useDiscardGuard`).
 * - 고치거나 답글을 쓰는 사이 그 댓글이 목록에서 빠져도 폼과 쓴 글은 남는다. 답글의 원 댓글은 내용 대신 까닭을 보인다(가려졌을 수 있다).
 * - 쓰는 사이 등록할 수 없게 되면(관리자가 닫음, 로그인이 끝남, 글이 없어짐 등) 폼과 쓴 글을 남기고 까닭을 알린다. 목록을 그리지 않게 되면
 *   쓰던 답글과 수정은 어느 댓글의 것인지와 함께 남긴다.
 * - 회원으로 쓰는 사이 로그인이 끝나면(다른 탭의 로그아웃, 세션 만료) 쓴 글을 남기고, 새 창에서 로그인하는 링크와(비회원 댓글도 받는
 *   글이면) 비회원으로 등록하는 방법을 알린다. 다시 로그인하면 같은 회원인지 확인할 때까지 쓰던 것을 가리고, 다른 회원이면 지우고 그렇게
 *   했다고 알린다.
 * - 공개되면 새 댓글로 초점을 옮기고 알린다. 승인 대기면 폼 위의 상태 문단으로 초점을 옮긴다.
 * - 비회원이 댓글·답글을 등록하면 대화상자에서 닉네임·비밀번호와 선택 이메일을 받는다(`GuestDialog`). 회원은 바로 등록한다.
 * - 비회원 고치기·지우기는 그 댓글 아래 펼침 폼(비밀번호)이고, 회원 지우기는 확인 대화상자다.
 * - 내 댓글 관리(고치기·지우기)는 작성자 줄 끝에, 남의 댓글에 하는 동작(답글·신고)은 본문 아래에 나눠 둔다.
 * - 주소가 댓글을 가리키면(`…#comment-12`, 답글 알림 메일·내가 쓴 댓글·신고 화면의 링크) 그 댓글이 있는 쪽을 받아 그 댓글로 한 번 옮긴다.
 *   지워졌거나 볼 수 없는 댓글이면 댓글 제목으로 가고 까닭을 적는다.
 */
export function Comments({ target, classNames = {}, client }: CommentsProps) {
  const t = useCommentT();
  const locale = useLocale();
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const queryClient = useQueryClient();
  const hinted = useMemberHint();
  const commentApi = useMemo(() => createCommentApi(client), [client]);
  const http = client ?? defaultClient;
  const [page, setPage] = useState(1);
  const [open, setOpen] = useState<OpenForm | null>(null);
  const [reporting, setReporting] = useState<Reporting | null>(null);
  const [added, setAdded] = useState<CommentView[]>([]);
  const [removed, setRemoved] = useState<number[]>([]);
  const [status, setStatus] = useState<string | null>(null);
  // 비회원이 이 화면에서 적은 닉네임과 이메일: 새 댓글과 답글의 대화상자를 다시 열 때 채운다
  const [guestContact, setGuestContact] = useState<GuestContact>({ nickname: '', email: '' });
  const [result, setResult] = useState<ChangeResult | null>(null);
  // 댓글 하나의 알림을 켜고 끈 결과. 제목 아래의 결과는 긴 목록에서 보이지 않으므로 그 댓글의 버튼 아래에도 적는다
  const [noticeResult, setNoticeResult] = useState<(ChangeResult & { id: number }) | null>(null);
  const location = useLocation();
  const navigationType = useNavigationType();
  const navigate = useNavigate();
  const [linked, setLinked] = useState<LinkedComment>(() => ({
    key: location.key,
    id: linkedCommentId(location.hash),
    found: null,
  }));
  if (linked.key !== location.key) {
    // 뒤로·앞으로 가기는 라우터가 저장한 스크롤을 되살린다: 다시 옮기지 않는다
    const back = navigationType === NavigationType.Pop;
    setLinked({ key: location.key, id: back ? null : linkedCommentId(location.hash), found: null });
  }
  const movedTo = useRef<string | null>(null);
  // 다음 그리기 뒤에 초점을 받을 곳: 댓글 번호나 댓글 제목. 그리기를 부르는 상태 변경과 함께 정한다
  const pendingFocus = useRef<number | 'title' | null>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const statusRef = useRef<HTMLParagraphElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const discard = useDiscardGuard(titleRef);
  const triggers = useRef(new Map<string, HTMLButtonElement>());
  const titleId = useId();

  // 댓글 대상의 공개 범위는 백엔드의 값을 쓴다(첫 HTML에 실려 있으면 다시 묻지 않는다).
  // 묻지 못했으면 공개 대상으로 본다: 회원 전용 대상이면 공개 API가 404라 아무것도 그리지 않을 뿐 새지 않는다
  const targetsUrl = apiUrl(COMMENT_TARGETS_URL);
  const targets = useQuery({
    queryKey: apiKey(targetsUrl),
    queryFn: ({ signal }) => http.get<CommentTargets>(targetsUrl, { signal }),
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });
  const targetsKnown = targets.data !== undefined || targets.isError;
  const membersOnly = targets.data?.membersOnlyTypes.includes(target.type) ?? false;
  // 회원만 보는 글의 댓글은 공개 API에 없다: 로그인 표시가 없어도 회원 영역만 부른다(401이면 로그인 안내)
  // 바뀐 약관에 아직 동의하지 않은 회원은 회원 영역이 403이다: 공개된 글이면 비회원과 같은 목록을 본다
  const unagreed = useMemberTermsUnagreed();
  const unagreedId = useUnagreedMemberId();
  const [termsBlocked, setTermsBlocked] = useState(unagreed);
  // 약관에 동의한 뒤 회원 목록을 받는 중인지. 받을 때까지는 누가 쓰는지 몰라 비회원의 양식이나 로그인이 끝났다는 안내를 잠깐도 보이지 않는다
  const [termsSettling, setTermsSettling] = useState(false);
  const asMember = membersOnly || (hinted && !termsBlocked);
  const url = apiUrl(
    asMember ? memberCommentsUrl(target, page, linked.id) : commentsUrl(target, page, linked.id),
  );
  const list = useQuery({
    enabled: targetsKnown,
    queryKey: apiKey(url),
    // 쪽을 바꾸는 동안 앞 쪽을 그대로 두어 댓글 자리가 접혔다 펴지지 않게 한다. 다른 글의 댓글은 이어 보이지 않는다
    placeholderData: (previous: CommentPage | undefined, previousQuery) =>
      previousQuery !== undefined && sameTarget(previousQuery.queryKey, target)
        ? previous
        : undefined,
    queryFn: async ({ signal }) => {
      try {
        // 공개 목록은 30초 동안 브라우저 캐시에 남는다. 거기서 읽으면 방금 고친 댓글의 옛 글과 옛 버전이 와서 다시 고칠 때 거부된다
        return await http.get<CommentPage>(url, { signal, cache: 'no-cache' });
      } catch (error) {
        if (hinted && isApiError(error, 'unauthorized')) {
          // 세션이 끝났다: 표시를 지우면 공개 목록으로 다시 부른다
          setMemberHint(false);
        }
        if (isTermsAgreementRequired(error)) setMemberTermsUnagreed(true);
        throw error;
      }
    },
    retry: false,
  });
  // 받아 둔 목록이 지금 로그인한 회원의 것이 아니다: 다시 로그인한 회원이 동의하지 않아 목록을 새로 받지 못했다
  const listOfOther =
    unagreedId !== null &&
    typeof list.data?.viewerId === 'number' &&
    list.data.viewerId !== unagreedId;
  // 회원으로 이미 연 댓글은 바꾸지 않는다: 쓰는 사이 약관이 시행돼도 양식이 사라져 쓴 글을 잃지 않는다(막힌 까닭은 양식의 알림과 띠가 말한다)
  if (termsBlocked !== unagreed && (!unagreed || list.data === undefined || listOfOther)) {
    setTermsBlocked(unagreed);
    setTermsSettling(!unagreed);
  } else if (termsSettling && !list.isPlaceholderData) {
    setTermsSettling(false);
  }
  // 회원만 보는 글은 로그인이 끝나도 부르는 주소가 같다: 끝난 때에 받아 둔 목록은 더 회원의 것으로 보지 않는다
  const [seenHint, setSeenHint] = useState(hinted);
  const [endedAt, setEndedAt] = useState<number | null>(null);
  // 로그인이 끝난 뒤 새 목록을 아직 받지 못했다. 그동안 이어 보이는 앞 목록은 끝난 회원의 것일 수 있어, 지금의 회원으로 보지 않는다
  const [previousEnded, setPreviousEnded] = useState(false);
  if (seenHint !== hinted) {
    setSeenHint(hinted);
    if (!hinted) {
      setPreviousEnded(true);
      if (membersOnly) setEndedAt(list.dataUpdatedAt);
    }
  }
  const ended = membersOnly && endedAt !== null && endedAt === list.dataUpdatedAt;
  if (previousEnded && seenHint === hinted && !ended && !list.isPlaceholderData && list.isSuccess) {
    setPreviousEnded(false);
  }
  useEffect(() => {
    if (!hinted) {
      // 앞 회원으로 받은 목록을 버린다: 다음에 로그인한 회원에게 보이거나, 누가 로그인했는지를 잘못 알려 주지 않는다
      for (const path of [MEMBER_COMMENTS_URL, MEMBER_COMMENTS_PENDING_URL]) {
        queryClient.removeQueries({ queryKey: [path], type: 'inactive' });
      }
    } else if (ended) {
      void queryClient.invalidateQueries({ queryKey: [MEMBER_COMMENTS_URL] });
    }
  }, [hinted, ended, queryClient]);
  // 회원만 보는 글은 약관에 동의해도 부르는 주소가 같다: 막혔던 목록을 다시 받는다
  const listNeedsTerms = membersOnly && isTermsAgreementRequired(list.error);
  useEffect(() => {
    if (!unagreed && listNeedsTerms) {
      void queryClient.invalidateQueries({ queryKey: [MEMBER_COMMENTS_URL] });
    }
  }, [unagreed, listNeedsTerms, queryClient]);
  // 지금 이 화면을 보는 회원. 회원으로 받은 목록이 와야 안다
  const listOfEnded = ended || (previousEnded && list.isPlaceholderData);
  const viewer = asMember && !listOfEnded && !listOfOther ? (list.data?.viewerId ?? null) : null;
  const member = viewer !== null;
  const pendingKey = apiKey(
    apiUrl(`${MEMBER_COMMENTS_PENDING_URL}?type=${target.type}&id=${target.id}`),
  );
  const pending = useQuery({
    queryKey: pendingKey,
    queryFn: () => commentApi.pending(target, apiUrl),
    enabled:
      member && list.data?.policy.audience !== 'GUESTS' && list.data?.policy.audience !== 'OFF',
    retry: false,
  });
  // 로그인이 끝난 뒤에는 앞 회원의 승인 대기 댓글을 보이지 않는다
  const ownPendingItems = member ? (pending.data ?? []) : [];
  // 쓴 탭에서만 보이는 승인 대기 비회원 댓글. 글이 바뀌면 그 글의 것을 다시 읽는다.
  // 둔 뒤에 받은 목록에 같은 번호가 승인 대기가 아닌 상태로 있으면(승인·숨김·삭제) 뺀다
  const localKey = guestPendingKey(target);
  const [localState, setLocalState] = useState(() => ({
    key: localKey,
    items: loadGuestPending(localKey),
  }));
  const settled = settledIds(list.isPlaceholderData ? undefined : list.data?.items);
  const fetchedAt = list.dataUpdatedAt;
  const live = (item: GuestPending) => !(settled.has(item.id) && item.savedAt < fetchedAt);
  const stored = (
    localState.key === localKey ? localState.items : loadGuestPending(localKey)
  ).filter(live);
  // 관리자가 숨긴 댓글과 다른 쪽에 있는 댓글은 받은 목록으로 알 수 없다: 목록을 받을 때마다 한 번 상태를 묻는다. 묻지 못하면 앞서 안 상태를 둔다
  const asked = stored.slice(-GUEST_STATES_MAX);
  const answered = useQuery({
    enabled:
      list.data !== undefined &&
      !list.isPlaceholderData &&
      !member &&
      list.data.policy.audience !== 'OFF' &&
      list.data.policy.closedMode !== 'HIDE_ALL' &&
      asked.length > 0,
    queryKey: [COMMENT_GUEST_STATES_URL, localKey, fetchedAt],
    placeholderData: (previous: GuestStatesAnswer | undefined, previousQuery) =>
      previousQuery?.queryKey[1] === localKey ? previous : undefined,
    queryFn: () => askGuestStates(commentApi, asked),
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });
  const answer = answered.data;
  const local = applyGuestStates(stored, answer);
  // 확인한 상태도 저장소에 둔다: 새로 고칠 때 옛 상태("확인 중")가 잠깐이라도 보이지 않는다
  const localJson = JSON.stringify(local);
  if (localState.key !== localKey || JSON.stringify(localState.items) !== localJson) {
    // 목록에서 본 댓글과 확인한 상태를 굳힌다: 그러지 않으면 그 댓글이 없는 쪽으로 옮기거나 다음 확인이 실패할 때 "확인 중"으로 되살아난다
    setLocalState({ key: localKey, items: local });
  }
  useEffect(() => {
    saveGuestPending(localKey, JSON.parse(localJson) as GuestPending[]);
  }, [localKey, localJson]);
  // 쓰던 새 댓글. 등록할 수 없게 되거나 목록을 잃어도 이 값이 있으면 폼을 그대로 그린다
  const [draftState, setDraftState] = useState<(WriteDraft & { key: string }) | null>(null);
  const keepDraft = useCallback(
    (draft: WriteDraft | null) => {
      setDraftState(draft === null ? null : { ...draft, key: localKey });
    },
    [localKey],
  );
  const draft = draftState?.key === localKey ? draftState : null;
  // 펼친 답글·수정 폼에 쓰던 것이 있는지와 그 폼을 그대로 그리는 데 필요한 값. 목록을 그리지 않게 되어도 이 값이 있으면 폼을 남긴다
  const [openDraft, setOpenDraft] = useState<WriteDraft | null>(null);
  const [openedHidden, setOpenedHidden] = useState<OpenedHidden[]>([]);
  const markHidden = useCallback((id: number, changed: boolean) => {
    setOpenedHidden((current) =>
      current.map((one) => (one.held.comment.id === id ? { ...one, changed } : one)),
    );
  }, []);
  const dropHidden = useCallback((id: number) => {
    setOpenedHidden((current) => current.filter((one) => one.held.comment.id !== id));
  }, []);
  // 쓰던 것(새 댓글, 답글, 수정, 신고)의 주인. 회원으로 로그인한 동안 쓴 것이면 그 회원이고, 로그인이 끝나도 남긴다.
  // 다른 회원이 로그인하면 지운다: 앞 회원의 글이 다음 회원에게 보이거나 그 이름으로 등록되면 안 된다
  const [writer, setWriter] = useState<number | null>(null);
  const [memberChanges, setMemberChanges] = useState(0);
  const writing = draft !== null || reporting !== null || (open !== null && open.kind !== 'delete');
  // 약관에 동의하지 않은 회원은 목록으로 알 수 없어 회원 모듈이 알려 준 것을 쓴다
  const current = viewer ?? (hinted ? unagreedId : null);
  // 쓰는 사이 로그인이 끝난 뒤 지금의 회원이 쓰던 회원과 같은지 아직 확인하지 못했다
  const [unconfirmed, setUnconfirmed] = useState(false);
  if (!writing) {
    if (writer !== null) setWriter(null);
    if (unconfirmed) setUnconfirmed(false);
  } else if (current !== null && writer === null) {
    setWriter(current);
  } else if (current !== null && writer !== current) {
    setWriter(null);
    setUnconfirmed(false);
    setDraftState(null);
    setOpen(null);
    setReporting(null);
    setGuestContact({ nickname: '', email: '' });
    setAdded([]);
    setStatus(null);
    setNoticeResult(null);
    setResult({ text: t('kasl.comment.memberChanged'), tone: 'info' });
    setMemberChanges(memberChanges + 1);
  } else if (unconfirmed !== (writer !== null && current === null && (unconfirmed || !hinted))) {
    setUnconfirmed(!unconfirmed);
  }
  // 다시 로그인한 회원이 누구인지 확인할 때까지 앞서 쓰던 것을 지우지 않고 가린다. 확인이 늦거나 실패해도 같다
  const concealing = unconfirmed && hinted;
  const concealReason: ConcealReason = unagreed
    ? 'terms'
    : list.isError && !list.isFetching
      ? 'failed'
      : 'checking';
  const concealNoticed = useConcealmentNotice(concealing);
  const concealMessage = concealNoticed ? t(CONCEALED_KEYS[concealReason]) : null;
  useEffect(() => {
    if (concealMessage !== null) announce(concealMessage);
  }, [concealMessage]);
  const concealed: Concealment | null = concealing
    ? {
        notice: concealNoticed ? (
          <ConcealedNotice
            reason={concealReason}
            onRetry={() => void list.refetch()}
            classNames={classNames}
          />
        ) : null,
      }
    : null;
  // 회원으로 쓰던 것이 있는데 로그인이 끝났다
  const signedOut = writer !== null && !member;
  // 다른 글로 옮기거나 다른 회원이 로그인하면 새 댓글 폼을 새로 시작한다
  const formKey = `${localKey}:${memberChanges}`;
  const updateLocal = (change: (items: GuestPending[]) => GuestPending[]) => {
    setLocalState((current) => {
      const before = current.key === localKey ? current.items : loadGuestPending(localKey);
      return { key: localKey, items: change(applyGuestStates(before.filter(live), answer)) };
    });
  };

  useLayoutEffect(() => {
    const target = pendingFocus.current;
    if (target === null) return;
    const element =
      target === 'title' ? titleRef.current : document.getElementById(`comment-${target}`);
    if (element !== null) {
      focusByCode(element);
      pendingFocus.current = null;
    }
  });

  // 링크가 가리키는 댓글로 한 번 옮긴다. 움직임을 줄이기로 한 방문자도 있으므로 늘 바로 옮긴다(부드러운 스크롤을 쓰지 않는다)
  useLayoutEffect(() => {
    if (linked.id === null || linked.found === null || movedTo.current === linked.key) return;
    movedTo.current = linked.key;
    const element = linked.found
      ? document.getElementById(`comment-${linked.id}`)
      : titleRef.current;
    if (element === null) return;
    element.scrollIntoView({ block: 'start', behavior: 'instant' });
    focusByCode(element, { preventScroll: true });
    if (!linked.found) announce(t('kasl.comment.linked.missing'));
  }, [linked, t]);

  // 쓰던 폼을 지웠으면 알리고, 그 폼에 있던 초점은 댓글 제목으로 옮긴다
  const memberChangedText = t('kasl.comment.memberChanged');
  useLayoutEffect(() => {
    if (memberChanges === 0) return;
    announce(memberChangedText);
    if (document.activeElement === document.body && titleRef.current !== null) {
      focusByCode(titleRef.current, { preventScroll: true });
    }
  }, [memberChanges, memberChangedText]);

  const sectionRef = useRef<HTMLElement>(null);
  const reserved = useReservedHeight(sectionRef);

  // 지우기로 한 확인 대화상자가 함께 닫힌 뒤에(배경의 `inert`가 풀린 뒤에) 연 버튼으로 옮긴다
  const focusTrigger = useCallback(
    (key: string) => {
      focusAfterRender(() => triggers.current.get(key) ?? null);
    },
    [focusAfterRender],
  );
  const closeForm = useCallback(
    (key: string) => {
      setOpen(null);
      // 쓰는 사이 목록에서 빠진 댓글이면 연 버튼이 없다: 댓글 제목으로 옮긴다
      focusAfterRender(() => triggers.current.get(key) ?? titleRef.current);
    },
    [focusAfterRender],
  );

  const writeFormProps = {
    api: commentApi,
    target,
    heading: t('kasl.comment.form.title'),
    classNames,
    guestContact,
    onGuestContact: setGuestContact,
    statusRef,
    status,
    onDraft: keepDraft,
    signedOut,
  };
  // 쓰던 새 댓글을 등록할 수 없는 까닭과 함께 그린다. 쓰던 것이 없으면 그리지 않는다. 목록이 있는 자리는 `onWritten`만 다르게 준다.
  // 쓸 수 있을 때의 폼과 같은 key로 `section`의 바로 아래에 두어야 한다: 그래야 같은 폼으로 남아 쓴 글과 초점을 지킨다
  const blockedForm = (reason: ReactNode, resume?: WriteResume) =>
    draft !== null && (
      <WriteForm
        key={formKey}
        {...writeFormProps}
        policy={draft.policy}
        memberId={draft.memberId}
        blocked={reason}
        concealed={concealed}
        resume={resume}
        // 막히기 직전에 보낸 글이 등록되었다. 목록이 없으므로 폼 위에 적는다
        onWritten={(receipt) => {
          setStatus(
            t(
              receipt.status === 'PUBLISHED'
                ? 'kasl.comment.result.published'
                : 'kasl.comment.result.pending',
            ),
          );
        }}
      />
    );

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['/api/public/comments'] });
    void queryClient.invalidateQueries({ queryKey: ['/api/member/comments'] });
  };
  const held =
    open !== null && open.kind !== 'delete' && open.held?.target === localKey ? open.held : null;
  // 목록을 그리지 않게 되어도 남길 답글이나 수정
  const kept = held !== null && openDraft !== null ? { comment: held, draft: openDraft } : null;
  const keptReply = kept !== null && open?.kind === 'reply';
  const keptHidden = openedHidden.filter((one) => one.changed && one.held.target === localKey);
  const formKept = kept !== null || keptHidden.length > 0;
  // 어느 자리에서나 `section`의 바로 아래에 같은 key로 둔다: 목록을 다시 받지 못하는 동안에도 적던 신고를 잃지 않는다
  const reportDialog = reporting !== null && (
    <ReportDialog
      key="report"
      open
      title={
        concealed === null ? (
          <NamedText
            format={(value) => t('kasl.comment.action.report', { name: value })}
            name={reporting.name}
            className={classNames.actionName}
          />
        ) : (
          <span style={concealed.notice === null ? concealedProps(concealed).style : undefined}>
            {t('kasl.comment.report.concealedTitle')}
          </span>
        )
      }
      targetType="comment"
      targetId={reporting.id}
      signedIn={member}
      concealed={concealed}
      classNames={classNames}
      onReported={refresh}
      onClose={() => {
        // 신고하는 사이 댓글이 가려졌으면 연 버튼이 없다: 그 댓글의 자리(없으면 댓글 제목)로 초점을 옮긴다
        if (!triggers.current.has(`report-${reporting.id}`)) {
          pendingFocus.current =
            document.getElementById(`comment-${reporting.id}`) === null ? 'title' : reporting.id;
        }
        setReporting(null);
        focusTrigger(`report-${reporting.id}`);
      }}
    />
  );
  // 다른 곳에서 먼저 고친 댓글(409)의 지금 글과 버전. 목록에 없거나 이제 고칠 수 없으면 null, 다시 받지 못하면 던진다
  // (`throwOnError`가 없으면 받지 못했을 때 앞서 받은 옛 글이 새것처럼 온다)
  const reload = async (id: number): Promise<EditableComment | null> => {
    const [fresh, own] = await Promise.all([
      list.refetch({ throwOnError: true }),
      member ? pending.refetch({ throwOnError: true }) : null,
    ]);
    const found = findComment([...(fresh.data?.items ?? []), ...(own?.data ?? [])], id);
    if (hasBody(found)) {
      // 폼은 이제 이 글에서 다시 시작한다: 사본도 바꾼다
      setOpen((form) =>
        form?.kind === 'edit' && form.id === id && form.held !== null
          ? { ...form, held: { ...form.held, comment: found } }
          : form,
      );
    }
    return editable(found);
  };
  // 이 탭에서만 보이는 승인 대기 댓글의 기록에서 뺀다
  const forget = (id: number) => {
    updateLocal((current) => current.filter((item) => item.id !== id));
  };
  // 비회원이 고쳐 승인 대기가 된 댓글도 이 탭의 "확인 중인 내 댓글"로 남긴다
  const keepEdited = (before: CommentView, receipt: CommentReceipt, body: string) => {
    updateLocal((current) => [
      ...current.filter((item) => item.id !== before.id),
      {
        id: before.id,
        parentId: before.parentId,
        nickname: before.author.name ?? '',
        body,
        createdAt: before.createdAt,
        edited: true,
        // 공개됐던 댓글을 고친 것이면 이메일을 남겼는지 알 수 없다(서버도 알리지 않는다): 이메일 이야기를 하지 않는다
        emailGiven: current.find((item) => item.id === before.id)?.emailGiven ?? false,
        version: receipt.version,
        savedAt: Date.now(),
        stateToken: receipt.stateToken ?? '',
        state: 'PENDING',
      },
    ]);
  };
  // 목록을 그리지 않는 자리에 쓰던 답글이나 수정만 남긴다. 구조는 목록과 같다(`LIST_KEY`). 댓글의 내용은 보이지 않는다
  const keptForm = (
    replyBlocked: ReactNode,
    /** 고친 글을 저장할 수 없는 까닭. 폼이 스스로 알리거나 저장할 수 있으면 없다 */
    editBlocked?: string,
    resume?: WriteResume,
  ) => {
    const forms = [
      ...(kept === null
        ? []
        : [{ held: kept.comment, policy: kept.draft.policy, memberId: kept.draft.memberId }]),
      ...keptHidden.map(({ held, policy }) => ({ held, policy, memberId: null })),
    ];
    if (forms.length === 0) return null;
    const article = ({ held, policy, memberId }: (typeof forms)[number]) => {
      const { comment } = held;
      const own = !member && local.some((item) => item.id === comment.id);
      // 댓글이 화면에 없으므로 결과는 글로 남기고 댓글 제목으로 초점을 옮긴다. 함께 남은 다른 댓글의 폼은 그대로 둔다
      const settled = (text: string, tone: ChangeResult['tone'] = 'success') => {
        setOpen((form) => (form?.id === comment.id ? null : form));
        setResult({ text, tone });
        announce(text);
        pendingFocus.current = 'title';
        refresh();
      };
      return (
        <CommentArticle
          comment={comment}
          classNames={classNames}
          open={open}
          openForm={() => undefined}
          closeForm={closeForm}
          openReport={() => undefined}
          discard={discard}
          triggers={triggers}
          canReply={false}
          viewer={memberId}
          signedOut={signedOut}
          replyBlocked={replyBlocked}
          concealed={concealed}
          resume={resume}
          api={commentApi}
          target={target}
          policy={policy}
          guestContact={guestContact}
          onGuestContact={setGuestContact}
          // 목록을 잃기 직전에 보낸 답글이 등록되었다
          onWritten={(receipt) => {
            settled(
              t(
                receipt.status === 'PUBLISHED'
                  ? 'kasl.comment.result.published'
                  : 'kasl.comment.result.pending',
              ),
            );
          }}
          onChanged={(id, receipt, body) => {
            if (receipt === 'deleted') return;
            if (receipt.status === 'PENDING' && !member && body !== undefined) {
              keepEdited(comment, receipt, body);
            } else if (own) forget(id);
            settled(
              t(
                receipt.status === 'PENDING'
                  ? 'kasl.comment.result.editPending'
                  : receipt.status === 'HIDDEN'
                    ? 'kasl.comment.result.editHidden'
                    : 'kasl.comment.result.edited',
              ),
            );
          }}
          local={own}
          localEmail={false}
          orphan={false}
          unlisted={{ editBlocked }}
          onGone={(id) => {
            forget(id);
            settled(t('kasl.comment.guestPending.gone'), 'info');
          }}
          onReload={reload}
          onOpenDraft={setOpenDraft}
          hiddenEdit={{
            onOpen: () => undefined,
            onDraft: markHidden,
            onClose: dropHidden,
            focusTitle: () => {
              focusAfterRender(titleRef);
            },
          }}
          noticeResult={null}
        />
      );
    };
    // 목록과 같은 차례로 둔다. 같은 원 댓글에 달린 것은 그 `li` 하나에 모은다
    const roots = [...new Map(forms.map(({ held }) => [held.root.id, held])).values()].sort(
      (a, b) => a.rootIndex - b.rootIndex,
    );
    return (
      <ol key={LIST_KEY} className={classNames.list}>
        {roots.map(({ root }) => {
          const inRoot = forms.filter(({ held }) => held.root.id === root.id);
          const own = inRoot.find(({ held }) => held.replyIndex === null);
          const replies = inRoot
            .filter(({ held }) => held.replyIndex !== null)
            .sort((a, b) => (a.held.replyIndex ?? 0) - (b.held.replyIndex ?? 0));
          return (
            <li key={root.id} className={classNames.item}>
              {own !== undefined && article(own)}
              {replies.length > 0 && (
                <ol className={classNames.replies}>
                  {replies.map((reply) => (
                    <li key={reply.held.comment.id} className={classNames.item}>
                      {article(reply)}
                    </li>
                  ))}
                </ol>
              )}
            </li>
          );
        })}
      </ol>
    );
  };

  // 댓글 자리를 그리지 않는 글: 쓰던 것이 있을 때만 제목과 그 폼을 남긴다
  const blockedOnly = (reason: string, editReason: string) =>
    draft === null && !formKept && reporting === null ? null : (
      <section
        ref={sectionRef}
        aria-labelledby={titleId}
        className={classNames.root}
        style={reserved}
        data-kasl-comments="unavailable"
      >
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
          {t('kasl.comment.title')}
        </h2>
        {keptForm(reason, editReason)}
        {reportDialog}
        {blockedForm(reason)}
      </section>
    );

  // 로그인이 끝난 뒤 다시 로그인한 회원이 동의해야 하면 앞서 받은 목록이 있어도 같다: 그 목록은 이 회원의 것이 아닐 수 있다
  const needsAgreement = listNeedsTerms && (list.data === undefined || ended || listOfOther);
  if (needsAgreement || (membersOnly && isApiError(list.error, 'unauthorized'))) {
    const gateReason = needsAgreement ? (
      <TermsLink classNames={classNames} message={t('kasl.comment.membersOnlyTerms')} newWindow />
    ) : (
      <LoginLink classNames={classNames} message={t('kasl.comment.membersOnlyLogin')} newWindow />
    );
    const gateResume = needsAgreement ? 'terms' : signedOut ? 'login' : 'guest';
    return (
      <section
        ref={sectionRef}
        aria-labelledby={titleId}
        className={classNames.root}
        style={reserved}
        data-kasl-comments={needsAgreement ? 'terms' : 'login'}
      >
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
          {t('kasl.comment.title')}
        </h2>
        {needsAgreement && memberChanges > 0 && result !== null && (
          <p className={classNames.status} data-kasl-comment-result="">
            <ToneIcon tone={result.tone} />
            {result.text}
          </p>
        )}
        {draft !== null || formKept ? null : needsAgreement ? (
          <TermsHint classNames={classNames} message={t('kasl.comment.membersOnlyTerms')} />
        ) : (
          <LoginHint classNames={classNames} message={t('kasl.comment.membersOnlyLogin')} />
        )}
        {keptForm(gateReason, undefined, gateResume)}
        {reportDialog}
        {blockedForm(gateReason, gateResume)}
      </section>
    );
  }
  const needsList = t('kasl.comment.write.needsList');
  const needsListToEdit = t('kasl.comment.write.needsList.edit');
  // 앞서 받은 목록이 있으면 다시 받기에 실패해도 그대로 둔다: 고치던 폼이 사라지면 쓴 글을 잃는다. 이제 없거나 볼 수 없는 글이면 치운다
  if (
    list.isError &&
    (list.data === undefined ||
      isApiError(list.error, 'not-found') ||
      isApiError(list.error, 'unauthorized'))
  ) {
    // 댓글을 받지 않는 글(404 등, 다시 불러도 같은 4xx)이면 아무것도 그리지 않는다
    if (isClientError(list.error)) {
      return isApiError(list.error, 'not-found')
        ? blockedOnly(t('kasl.comment.policy.unavailable'), t('kasl.comment.policy.unavailable'))
        : blockedOnly(needsList, needsListToEdit);
    }
    // 서버 오류·연결 문제는 댓글이 없는 글처럼 숨기지 않고 알린다
    return (
      <section
        ref={sectionRef}
        aria-labelledby={titleId}
        className={classNames.root}
        style={reserved}
        data-kasl-comments="failed"
      >
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
          {t('kasl.comment.title')}
        </h2>
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.comment.loadFailed')}
        </p>
        <p>
          <button
            type="button"
            className={classNames.secondaryButton}
            onClick={() => void list.refetch()}
          >
            {t('kasl.comment.retry')}
          </button>
        </p>
        {keptForm(needsList, needsListToEdit)}
        {reportDialog}
        {blockedForm(needsList)}
      </section>
    );
  }
  // 첫 응답 전: 제목과 불러오는 중 문단으로 자리를 먼저 세운다. 바쁨(aria-busy)은 알림 없이 상태만 알린다
  if (list.isPending) {
    return (
      <section
        ref={sectionRef}
        aria-labelledby={titleId}
        aria-busy="true"
        className={classNames.root}
        style={reserved}
        data-kasl-comments="loading"
      >
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
          {t('kasl.comment.title')}
        </h2>
        <p className={classNames.lead}>{t('kasl.comment.loading')}</p>
        {keptForm(needsList, needsListToEdit)}
        {reportDialog}
        {blockedForm(needsList)}
      </section>
    );
  }
  const data = list.data;
  const policy = data.policy;
  // 댓글 설정에서 댓글을 받지 않게 한 글이면 아무것도 그리지 않는다
  if (policy.audience === 'OFF') {
    return blockedOnly(t('kasl.comment.policy.unavailable'), t('kasl.comment.policy.unavailable'));
  }
  // 이 탭의 승인 대기 댓글은 비회원으로 볼 때만 끼운다(회원은 서버가 자기 승인 대기를 준다)
  const inserted = member
    ? []
    : local.filter((item) => item.state === 'PENDING' || item.state === 'HIDDEN');
  const localViews = inserted.map(guestPendingView);
  // 관리자가 확인을 마쳐 공개 목록에 있지만 지금 받은 목록에는 없는 내 댓글
  const elsewhere = member ? [] : local.filter((item) => !inserted.includes(item));
  const localIds = new Set(localViews.map((comment) => comment.id));
  const emailIds = new Set(local.filter((item) => item.emailGiven).map((item) => item.id));
  const listed = merge(data.items, added, removed, ownPendingItems, localViews);
  // 고치거나 답글을 쓰는 중인 댓글이 받은 목록에서 빠졌거나 자리만 남았다: 폼이 있는 동안 사본을 그린다
  const orphan = held !== null && !hasBody(findComment(listed, held.comment.id));
  const items = orphan ? withHeld(listed, held) : listed;
  // 받은 목록에서 링크가 가리키는 댓글을 찾는다. 확인 중인 내 댓글은 따로 오므로 그것까지 받은 뒤에 정한다
  if (
    linked.id !== null &&
    linked.found === null &&
    linked.key === location.key &&
    !list.isPlaceholderData &&
    !pending.isLoading
  ) {
    setLinked({ ...linked, found: findComment(items, linked.id) !== undefined });
  }
  // 목록에 함께 보이는 확인 중인 내 댓글의 수. 공개된 댓글의 수(`data.total`)와 나눠 적는다
  const ownPendingIds = new Set(
    [...ownPendingItems, ...localViews, ...added]
      .filter((comment) => comment.state === 'PENDING')
      .map((comment) => comment.id),
  );
  const ownPending = items
    .flatMap((comment) => [comment, ...comment.replies])
    .filter((comment) => comment.state === 'PENDING' && ownPendingIds.has(comment.id)).length;
  // 로그인했지만 바뀐 약관에 동의하지 않은 회원: 비회원의 양식을 주지 않고 동의하는 자리를 알린다
  const termsHeld = hinted && (termsBlocked || (termsSettling && list.isPlaceholderData));
  // 처리방침과 이용약관을 시행하기 전에는 비회원 댓글을 받지 않는다: 양식 대신 안내를 보인다(서버도 같은 순서로 거부한다)
  const guestsHeld =
    (policy.guestPrivacyPolicyPending || policy.guestTermsPending) &&
    (policy.audience === 'GUESTS' || policy.audience === 'BOTH');
  const guestPending = !member && !termsHeld && guestsHeld;
  const canWrite =
    !policy.closed &&
    !guestPending &&
    !termsHeld &&
    (member
      ? policy.audience !== 'GUESTS'
      : // 회원만 보는 글은 비회원 댓글을 받지 않는다(로그인이 끝난 뒤 목록을 다시 받기 전)
        !membersOnly && (policy.audience === 'GUESTS' || policy.audience === 'BOTH'));

  const written = (receipt: CommentReceipt, sent: WrittenValues, parentId?: number) => {
    // 등록한 답글의 폼만 닫는다: 새 댓글을 등록해도 쓰던 답글은 남는다
    const closeWritten = () => {
      setOpen((form) => (form?.kind === 'reply' && form.id === parentId ? null : form));
    };
    // 원 댓글이 목록에서 빠져 있으면 새 답글도 목록에 보이지 않는다: 제목으로 옮기고 결과를 글로 남긴다
    const unlisted = orphan && held.comment.id === parentId;
    setResult(null);
    setNoticeResult(null);
    // 이메일을 남긴 비회원에게 등록 안내 메일을 알리고, 인증 코드를 묻지 않았으면 그 까닭도 적는다. 결과 글에 이어 적어 한 번에 읽히게 한다
    const withEmail = (text: string) =>
      [
        text,
        ...(sent.emailGiven ? [t('kasl.comment.result.emailSaved')] : []),
        ...(sent.emailReused ? [t('kasl.comment.result.emailReused')] : []),
      ].join(' ');
    if (receipt.status === 'PUBLISHED' && receipt.comment !== null) {
      const comment = receipt.comment;
      setAdded((current) => [...current, { ...comment, parentId: parentId ?? null }]);
      setStatus(null);
      closeWritten();
      pendingFocus.current = unlisted ? 'title' : comment.id;
      // 이메일을 남겼으면 안내 메일(주소를 지우는 링크)이 가므로 제목 아래에 글로도 남긴다
      if (sent.emailGiven || unlisted) report(withEmail(t('kasl.comment.result.published')));
      else announce(t('kasl.comment.result.published'));
    } else {
      // 승인 대기 비회원 댓글은 이 탭의 "확인 중인 내 댓글"로 둔다. 봇 함정이면 번호가 없어 두지 않는다
      const id = receipt.id;
      const kept = !member && receipt.status === 'PENDING' && id !== null;
      if (kept) {
        updateLocal((current) => [
          ...current.filter((item) => item.id !== id),
          {
            id,
            parentId: parentId ?? null,
            nickname: sent.nickname.trim(),
            body: sent.body,
            createdAt: new Date().toISOString(),
            edited: false,
            emailGiven: sent.emailGiven,
            version: receipt.version,
            savedAt: Date.now(),
            stateToken: receipt.stateToken ?? '',
            state: 'PENDING',
          },
        ]);
      }
      setStatus(
        withEmail(t(kept ? 'kasl.comment.result.guestPending' : 'kasl.comment.result.pending')),
      );
      closeWritten();
      // 알림 줄은 늘 있지만 글은 이 렌더에 채워진다: 채워진 뒤에 옮겨야 낭독기가 빈 줄을 읽지 않는다
      focusAfterRender(statusRef);
    }
    refresh();
  };

  // 결과는 낭독기에 알리고 댓글 제목 아래에도 글로 남긴다(고친 댓글이 목록에서 빠지거나 지운 댓글이 사라져도 까닭이 보이게)
  const report = (text: string, tone: ChangeResult['tone'] = 'success') => {
    setStatus(null);
    setNoticeResult(null);
    setResult({ text, tone });
    announce(text);
  };
  const reportNotice = (id: number, text: string, tone: ChangeResult['tone'] = 'success') => {
    report(text, tone);
    setNoticeResult({ id, text, tone });
  };
  // 댓글 하나의 답글 알림: 저장한 뒤 화면에 든 사본(목록, 확인 중인 내 댓글, 방금 쓴 댓글)의 값만 바꾼다
  const toggleCommentNotice = async (id: number, enabled: boolean) => {
    try {
      const saved = await commentApi.setCommentNotice(id, enabled);
      const patch = (comment: CommentView): CommentView =>
        comment.id === id ? { ...comment, replyNotice: saved.enabled } : comment;
      queryClient.setQueryData<CommentPage>(apiKey(url), (current) =>
        current === undefined ? current : { ...current, items: current.items.map(patch) },
      );
      queryClient.setQueryData<CommentView[]>(pendingKey, (current) => current?.map(patch));
      setAdded((current) => current.map(patch));
      reportNotice(
        id,
        t(saved.enabled ? 'kasl.comment.notice.commentOn' : 'kasl.comment.notice.commentOff'),
      );
    } catch {
      reportNotice(id, t('kasl.comment.error.unknown'), 'danger');
    }
  };
  // 이 글의 댓글 알림(글쓴이에게만 있다)
  const togglePostNotice = async (enabled: boolean) => {
    try {
      const saved = await commentApi.setPostNotice(target, enabled);
      queryClient.setQueryData<CommentPage>(apiKey(url), (current) =>
        current === undefined || current.notice === null
          ? current
          : { ...current, notice: { ...current.notice, post: saved.enabled } },
      );
      report(t(saved.enabled ? 'kasl.comment.notice.postOn' : 'kasl.comment.notice.postOff'));
    } catch {
      report(t('kasl.comment.error.unknown'), 'danger');
    }
  };
  // 가린 비회원 댓글을 고친 것이면 다른 댓글의 펼침 폼은 그대로 둔다
  const closeOf = (id: number) => {
    setOpen((form) => (form?.id === id ? null : form));
  };
  const changed = (id: number, receipt: CommentReceipt | 'deleted', body?: string) => {
    closeOf(id);
    const isLocal = localIds.has(id);
    if (receipt === 'deleted') {
      const next = nextFocusAfter(items, id);
      setRemoved((current) => [...current, id]);
      if (isLocal) forget(id);
      report(t('kasl.comment.result.deleted'));
      pendingFocus.current = next ?? 'title';
    } else if (receipt.status === 'PENDING' && !member && body !== undefined) {
      const before = findComment(items, id);
      if (before !== undefined) keepEdited(before, receipt, body);
      report(t('kasl.comment.result.editPending'));
      pendingFocus.current = id;
    } else if (receipt.status === 'PENDING') {
      setRemoved((current) => [...current, id]);
      report(t('kasl.comment.result.editPending'));
      pendingFocus.current = 'title';
    } else if (receipt.status === 'HIDDEN') {
      // 개인정보 노출로 가린 댓글을 작성자가 고쳤다: 관리자가 확인할 때까지 가린 채로 둔다
      report(t('kasl.comment.result.editHidden'));
      pendingFocus.current = id;
    } else {
      if (isLocal) forget(id);
      // 방금 써서 아직 목록의 이 쪽에 없는 댓글도 고친 글과 새 버전으로 바꾼다
      const next = receipt.comment;
      if (next !== null) {
        setAdded((current) =>
          current.map((item) => (item.id === id ? { ...next, parentId: item.parentId } : item)),
        );
      }
      report(t('kasl.comment.result.edited'));
      pendingFocus.current = id;
    }
    refresh();
  };
  const openForm = (kind: OpenForm['kind'], id: number) => {
    discard.confirm(() => {
      setOpen(kind === 'delete' ? { kind, id } : { kind, id, held: hold(items, id, localKey) });
    }, OPEN_PLACE);
  };
  // 연 때의 자리를 적어 둔다: 목록을 그리지 않게 되면 그 자리에 폼만 남긴다
  const hiddenEdit: HiddenEditPlace = {
    onOpen: (id) => {
      const held = hold(items, id, localKey);
      if (held === null) return;
      setOpenedHidden((current) => [
        ...current.filter((one) => one.held.comment.id !== id),
        { held, policy, changed: false },
      ]);
    },
    onDraft: markHidden,
    onClose: dropHidden,
  };
  const openReport = (comment: CommentView) => {
    setReporting({ id: comment.id, name: authorName(comment, t) });
  };
  // 이 탭의 승인 대기 댓글을 여기서는 더 고칠 수 없다(관리자가 처리했거나 다른 탭에서 먼저 고쳤다): 빼고 까닭을 보인다
  const gone = (id: number, removed = false) => {
    closeOf(id);
    if (!removed && inserted.some((item) => item.id === id && item.state === 'HIDDEN')) {
      // 고치는 사이 관리자가 숨긴 것을 확인했다: 댓글에 그 사실이 적혀 있으므로 남겨 두고 그 댓글로 간다
      pendingFocus.current = id;
      refresh();
      return;
    }
    const next = nextFocusAfter(items, id);
    updateLocal((current) => current.filter((item) => item.id !== id));
    report(t('kasl.comment.guestPending.gone'), 'info');
    pendingFocus.current = next ?? 'title';
    refresh();
  };

  // 관리자가 기존 댓글도 숨긴 글: 목록·쪽 이동·폼 없이 안내만. 댓글은 지워지지 않았다(다시 열면 보인다)
  if (policy.closedMode === 'HIDE_ALL') {
    return (
      <section
        ref={sectionRef}
        aria-labelledby={titleId}
        className={classNames.root}
        style={reserved}
        data-kasl-comments="hidden"
      >
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
          {t('kasl.comment.title')}
        </h2>
        {result !== null && (
          <p
            className={result.tone === 'danger' ? classNames.alert : classNames.status}
            data-kasl-comment-result=""
          >
            <ToneIcon tone={result.tone} />
            {result.text}
          </p>
        )}
        {/* 쓰던 새 댓글이나 답글이 있으면 그 폼이 까닭을 알린다. 수정은 숨긴 동안에도 저장된다 */}
        {draft === null && !keptReply && (
          <p className={classNames.notice}>
            <ToneIcon tone="info" />
            {t('kasl.comment.policy.hidden')}
          </p>
        )}
        {/* 회원은 내 정보의 "내가 쓴 댓글"에서 지운다. 비회원은 여기서 비밀번호로 지울 수 없으므로 요구 창구를 알린다 */}
        {!member && (
          <p className={classNames.help} data-kasl-comment-hidden-request="">
            {t('kasl.comment.policy.hiddenDelete')}{' '}
            <Link to={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
              {t('kasl.comment.guestPending.requestLink')}
            </Link>
          </p>
        )}
        {keptForm(t('kasl.comment.policy.hidden'))}
        {reportDialog}
        {draft !== null && (
          <WriteForm
            key={formKey}
            {...writeFormProps}
            policy={draft.policy}
            memberId={draft.memberId}
            concealed={concealed}
            blocked={t('kasl.comment.policy.hidden')}
            onWritten={(receipt, sent) => {
              written(receipt, sent);
            }}
          />
        )}
      </section>
    );
  }
  // 지금 새 댓글을 등록할 수 없는 까닭. 아래에서 폼 대신 보이는 안내와 같은 차례다
  const blockedReason = (): ReactNode => {
    const loginMessage = t(
      signedOut
        ? 'kasl.comment.signedOut.login'
        : policy.audience === 'MEMBERS'
          ? 'kasl.comment.write.membersOnly'
          : 'kasl.comment.login',
    );
    if (policy.closed) return t('kasl.comment.policy.closed');
    if (guestPending) {
      const pendingText = t(
        policy.guestPrivacyPolicyPending
          ? 'kasl.comment.privacyPending'
          : 'kasl.comment.termsPending',
      );
      // 회원 댓글은 그대로 받는다
      return policy.audience === 'BOTH' && policy.membersAvailable ? (
        <>
          {pendingText} <LoginLink classNames={classNames} message={loginMessage} newWindow />
        </>
      ) : (
        pendingText
      );
    }
    if (policy.audience === 'GUESTS') return t('kasl.comment.policy.guestsOnly');
    return termsHeld ? (
      <TermsLink classNames={classNames} message={t('kasl.comment.terms')} newWindow />
    ) : (
      <LoginLink classNames={classNames} message={loginMessage} newWindow />
    );
  };
  // 그 까닭을 풀고 쓰던 글을 그대로 등록할 수 있는 길. 위의 까닭에 로그인이나 동의의 링크가 있을 때만 있다
  const blockedResume = (): WriteResume | undefined => {
    if (policy.closed || policy.audience === 'GUESTS') return undefined;
    if (guestPending && !(policy.audience === 'BOTH' && policy.membersAvailable)) return undefined;
    if (termsHeld) return 'terms';
    return signedOut ? 'login' : 'guest';
  };
  const resume = blockedResume();
  // 답글을 쓰는 사이 등록할 수 없게 된 까닭. 답글을 쓸 수 있으면 없다
  const replyBlocked = canWrite ? undefined : blockedReason();
  const notice = audienceNotice(policy, member && canWrite, guestsHeld, t);
  const noticesOn = data.notice?.all === true;
  // 글쓴이이거나 이 쪽에 내 원 댓글이 있으면 알림의 상태를 알린다
  const ownsPost = typeof data.notice?.post === 'boolean';
  const ownsRoot = items.some((comment) => typeof comment.replyNotice === 'boolean');
  return (
    <section
      ref={sectionRef}
      aria-labelledby={titleId}
      aria-busy={list.isPlaceholderData || undefined}
      className={classNames.root}
      style={reserved}
      data-kasl-comments=""
    >
      <h2 id={titleId} ref={titleRef} tabIndex={-1} className={classNames.title}>
        {t('kasl.comment.title')}{' '}
        <span className={classNames.count}>
          {ownPending > 0
            ? t('kasl.comment.count.withOwnPending', { count: data.total, pending: ownPending })
            : t('kasl.comment.count', { count: data.total })}
        </span>
      </h2>
      {linked.found === false && result === null && (
        <p className={classNames.notice} data-kasl-comment-linked="missing">
          <ToneIcon tone="info" />
          {t('kasl.comment.linked.missing')}
        </p>
      )}
      {result !== null && (
        <p
          className={result.tone === 'danger' ? classNames.alert : classNames.status}
          data-kasl-comment-result=""
        >
          <ToneIcon tone={result.tone} />
          {result.text}
        </p>
      )}
      {elsewhere.map((item) => (
        <p key={item.id} className={classNames.notice} data-kasl-comment-elsewhere="">
          <ToneIcon tone="info" />
          <span>
            {t(
              item.state === 'PUBLISHED'
                ? 'kasl.comment.guestPending.published'
                : 'kasl.comment.guestPending.listed',
            )}{' '}
            <Link
              to={{ search: location.search, hash: `#comment-${item.id}` }}
              className={classNames.link}
              onClick={(event) => {
                // 새 탭이나 새 창으로 열면 이 화면은 그대로다
                if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
                // 그 댓글이 있는 쪽을 새로 받으므로 펼친 폼이 사라진다: 쪽 이동처럼 먼저 묻는다
                event.preventDefault();
                discard.confirm(() => {
                  setOpen(null);
                  void navigate({ search: location.search, hash: `#comment-${item.id}` });
                });
              }}
            >
              {t('kasl.comment.guestPending.goTo', {
                time: formatDateTime(item.createdAt, locale),
              })}
            </Link>
          </span>
        </p>
      ))}
      {data.notice !== null && !data.notice.all && (ownsPost || ownsRoot) && (
        <p className={classNames.lead} data-kasl-comment-post-notice="">
          {t('kasl.comment.notice.allOff')}
        </p>
      )}
      {noticesOn && typeof data.notice?.post === 'boolean' && (
        <p className={classNames.actions} data-kasl-comment-post-notice="">
          <span>
            {t(data.notice.post ? 'kasl.comment.notice.post.on' : 'kasl.comment.notice.post.off')}
          </span>
          <NoticeToggle on={data.notice.post} onToggle={togglePostNotice} classNames={classNames}>
            {t(
              data.notice.post
                ? 'kasl.comment.notice.post.turnOff'
                : 'kasl.comment.notice.post.turnOn',
            )}
          </NoticeToggle>
        </p>
      )}
      {notice !== null && <p className={classNames.lead}>{notice}</p>}
      {items.length === 0 ? (
        <p className={classNames.lead}>{t('kasl.comment.empty')}</p>
      ) : (
        <ol key={LIST_KEY} className={classNames.list}>
          {items.map((comment) => (
            <li key={comment.id} className={classNames.item}>
              <CommentArticle
                comment={comment}
                classNames={classNames}
                open={open}
                openForm={openForm}
                closeForm={closeForm}
                openReport={openReport}
                discard={discard}
                triggers={triggers}
                canReply={
                  canWrite &&
                  comment.state === 'PUBLISHED' &&
                  !(orphan && comment.id === held.comment.id)
                }
                viewer={viewer}
                signedOut={signedOut}
                replyBlocked={replyBlocked}
                concealed={concealed}
                resume={resume}
                api={commentApi}
                target={target}
                policy={policy}
                guestContact={guestContact}
                onGuestContact={setGuestContact}
                onWritten={written}
                onChanged={changed}
                local={localIds.has(comment.id)}
                localEmail={emailIds.has(comment.id)}
                orphan={orphan && comment.id === held.comment.id}
                onGone={gone}
                onReload={reload}
                onOpenDraft={setOpenDraft}
                hiddenEdit={hiddenEdit}
                onToggleNotice={noticesOn ? toggleCommentNotice : undefined}
                noticeResult={noticeResult?.id === comment.id ? noticeResult : null}
              />
              {comment.replies.length > 0 && (
                <ol
                  className={classNames.replies}
                  aria-label={t('kasl.comment.replies', {
                    name: authorName(comment, t),
                    count: comment.replies.length,
                  })}
                >
                  {comment.replies.map((reply) => (
                    <li key={reply.id} className={classNames.item}>
                      <CommentArticle
                        comment={reply}
                        classNames={classNames}
                        open={open}
                        openForm={openForm}
                        closeForm={closeForm}
                        openReport={openReport}
                        discard={discard}
                        triggers={triggers}
                        canReply={false}
                        viewer={viewer}
                        signedOut={signedOut}
                        replyBlocked={replyBlocked}
                        concealed={concealed}
                        resume={resume}
                        api={commentApi}
                        target={target}
                        policy={policy}
                        guestContact={guestContact}
                        onGuestContact={setGuestContact}
                        onWritten={written}
                        onChanged={changed}
                        local={localIds.has(reply.id)}
                        localEmail={emailIds.has(reply.id)}
                        orphan={orphan && reply.id === held.comment.id}
                        onGone={gone}
                        onReload={reload}
                        onOpenDraft={setOpenDraft}
                        hiddenEdit={hiddenEdit}
                        noticeResult={null}
                      />
                    </li>
                  ))}
                </ol>
              )}
            </li>
          ))}
        </ol>
      )}
      {reportDialog}
      <Pagination
        page={data.page}
        pageCount={data.pageCount}
        label={t('kasl.comment.pageLabel')}
        onPageChange={(next) => {
          discard.confirm(() => {
            setPage(next);
            setLinked({ ...linked, id: null, found: null });
            setNoticeResult(null);
            setAdded([]);
            setOpen(null);
            pendingFocus.current = 'title';
            announce(t('kasl.comment.pageAnnounce', { page: next }));
          });
        }}
        {...PAGINATION_ARROWS}
        {...(classNames.pagination === undefined ? {} : { classNames: classNames.pagination })}
      />
      {canWrite ? (
        <WriteForm
          // 다른 글로 옮기면 새로 시작한다: 떠날 때 지워진다고 알린 글이 다음 글의 댓글 칸에 남지 않게
          key={formKey}
          {...writeFormProps}
          policy={policy}
          memberId={viewer}
          concealed={concealed}
          onWritten={(receipt, sent) => {
            written(receipt, sent);
          }}
        >
          {policy.illegalFilmingNotice && <IllegalFilmingNotice classNames={classNames} />}
          {/* 글이나 댓글이 보이지 않게 되면 비밀번호로 지울 자리도 없다. 적던 글이 사라지지 않게 새 창으로 연다 */}
          {!member && (
            <p className={classNames.help} data-kasl-comment-delete-request="">
              {t('kasl.comment.guestDelete')}{' '}
              <NewWindowLink href={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
                {t('kasl.comment.guestPending.requestLink')}
              </NewWindowLink>
            </p>
          )}
        </WriteForm>
      ) : draft !== null ? (
        <WriteForm
          key={formKey}
          {...writeFormProps}
          policy={draft.policy}
          memberId={draft.memberId}
          blocked={blockedReason()}
          concealed={concealed}
          resume={resume}
          onWritten={(receipt, sent) => {
            written(receipt, sent);
          }}
        />
      ) : policy.closed ? (
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {t('kasl.comment.policy.closed')}
        </p>
      ) : guestPending ? (
        <>
          <p
            className={classNames.notice}
            {...(policy.guestPrivacyPolicyPending
              ? { 'data-kasl-privacy-pending': '' }
              : { 'data-kasl-terms-pending': '' })}
          >
            <ToneIcon tone="info" />
            {t(
              policy.guestPrivacyPolicyPending
                ? 'kasl.comment.privacyPending'
                : 'kasl.comment.termsPending',
            )}
          </p>
          {/* 회원 댓글은 그대로 받는다 */}
          {policy.audience === 'BOTH' && policy.membersAvailable && (
            <LoginHint classNames={classNames} message={t('kasl.comment.login')} />
          )}
        </>
      ) : (
        policy.audience !== 'GUESTS' &&
        (termsHeld ? (
          <TermsHint classNames={classNames} message={t('kasl.comment.terms')} />
        ) : (
          policy.audience === 'MEMBERS' && (
            <LoginHint classNames={classNames} message={t('kasl.comment.login')} />
          )
        ))
      )}
    </section>
  );
}

/**
 * 댓글 자리의 최소 높이. 댓글은 첫 HTML에 없고 화면이 뜬 뒤에 오므로, 처음 그릴 때 댓글 자리의 위에서 첫 화면의 아래 끝까지를 잡아 둔다.
 * 그러면 아래 푸터가 처음부터 첫 화면 밖에 있어, 댓글이 와서 자리가 늘거나(댓글이 많을 때) 그대로여도(없을 때) 보이는 곳이 움직이지 않는다.
 * 잡은 높이는 그 글을 보는 동안 두어 응답이 짧아도(댓글을 닫은 글, 로그인 안내) 푸터가 다시 올라오지 않는다.
 * 댓글 자리가 이미 첫 화면 밖에서 시작하면(긴 글) 잡지 않는다.
 */
function useReservedHeight(ref: RefObject<HTMLElement | null>): CSSProperties | undefined {
  const [height, setHeight] = useState<number | null>(null);
  // 자리를 처음 그린 커밋에서 한 번 잰다(그리기 전이라 잡기 전의 모양은 보이지 않는다). 첫 그리기는 늘 불러오는 중 자리다
  useLayoutEffect(() => {
    if (height !== null || ref.current === null) return;
    const top = ref.current.getBoundingClientRect().top;
    setHeight(Math.max(0, Math.ceil(window.innerHeight - top)));
  }, [height, ref]);
  return height === null || height === 0 ? undefined : { minHeight: `${height}px` };
}

/** 앞 조회가 같은 글의 댓글인지(쪽이나 공개·회원 영역만 다르다) */
function sameTarget(previousKey: readonly unknown[], target: CommentTargetRef): boolean {
  const params = new URLSearchParams(typeof previousKey[1] === 'string' ? previousKey[1] : '');
  return params.get('type') === target.type && params.get('id') === String(target.id);
}

/** 회원만 댓글을 쓸 수 있는 글이나 회원만 보는 글을 로그인하지 않은 방문자가 볼 때 */
function LoginHint({ classNames, message }: { classNames: CommentClassNames; message: string }) {
  return (
    <Hint classNames={classNames}>
      <LoginLink classNames={classNames} message={message} />
    </Hint>
  );
}

/** 바뀐 이용약관에 아직 동의하지 않은 회원에게: 동의하는 자리는 내 정보다 */
function TermsHint({ classNames, message }: { classNames: CommentClassNames; message: string }) {
  return (
    <Hint classNames={classNames}>
      <TermsLink classNames={classNames} message={message} />
    </Hint>
  );
}

function Hint({ classNames, children }: { classNames: CommentClassNames; children: ReactNode }) {
  return (
    <p className={classNames.notice}>
      <ToneIcon tone="info" />
      <span>{children}</span>
    </p>
  );
}

/** 누가 쓸 수 있고 언제 공개되는지. 지금 쓸 수 있는 회원(`writingMember`)에게는 회원만 쓸 수 있다고 알리지 않는다 */
function audienceNotice(
  policy: CommentPolicy,
  writingMember: boolean,
  guestsHeld: boolean,
  t: Translate,
): string | null {
  if (policy.audience === 'MEMBERS') {
    if (writingMember) {
      return policy.memberReview === 'APPROVAL' ? t('kasl.comment.policy.memberApproval') : null;
    }
    return policy.memberReview === 'APPROVAL'
      ? `${t('kasl.comment.policy.membersOnly')} ${t('kasl.comment.policy.memberApproval')}`
      : t('kasl.comment.policy.membersOnly');
  }
  // 지금 받지 않는 비회원 댓글이 언제 공개되는지는 회원에게도 알리지 않는다: 받지 않는다는 사실과 어긋난다
  const guests = policy.guestReview === 'APPROVAL' && !guestsHeld;
  const members = policy.audience === 'BOTH' && policy.memberReview === 'APPROVAL';
  if (guests && members) return t('kasl.comment.policy.allApproval');
  if (guests) return t('kasl.comment.policy.guestApproval');
  if (members) return t('kasl.comment.policy.memberApproval');
  return null;
}

/**
 * 서버의 목록에 방금 쓴 댓글(캐시 때문에 아직 없을 수 있다)과 승인 대기인 내 댓글을 끼우고, 지운 댓글을 뺀다.
 * 이 탭의 승인 대기 비회원 댓글(`local`)은 서버 목록의 같은 번호(고치기 전 본문, 남에게 보이는 자리)보다 앞선다.
 */
function merge(
  fetched: CommentView[],
  added: CommentView[],
  removed: number[],
  pending: CommentView[],
  local: CommentView[] = [],
): CommentView[] {
  const mine = new Map(local.map((comment) => [comment.id, comment]));
  const own = (comment: CommentView): CommentView => {
    const found = mine.get(comment.id);
    return found === undefined ? comment : { ...found, replies: comment.replies };
  };
  const known = new Set<number>();
  for (const comment of fetched) {
    known.add(comment.id);
    for (const reply of comment.replies) known.add(reply.id);
  }
  const extra = [...added, ...pending, ...local].filter((comment) => !known.has(comment.id));
  const roots = [
    ...fetched.map((comment) => ({ ...own(comment), replies: comment.replies.map(own) })),
    ...extra
      .filter((comment) => comment.parentId === null)
      .map((comment) => ({ ...comment, replies: [] })),
  ];
  // 지우거나 고친 댓글은 다시 받아 오기 전까지 뺀다. 다시 받은 목록이 자리(삭제된 댓글입니다)로 주면 그것을 보인다
  const stale = (comment: CommentView) =>
    removed.includes(comment.id) && (comment.state === 'PUBLISHED' || comment.state === 'PENDING');
  return roots
    .filter((comment) => !stale(comment))
    .map((comment) => ({
      ...comment,
      replies: [
        ...comment.replies,
        ...extra.filter((reply) => reply.parentId === comment.id),
      ].filter((reply) => !stale(reply)),
    }));
}

/** 이 탭에서 승인 대기로 쓴 비회원 댓글들의 상태를 서버에 묻는다 */
async function askGuestStates(
  commentApi: CommentApi,
  asked: GuestPending[],
): Promise<GuestStatesAnswer> {
  const askedAt = Date.now();
  const { items } = await commentApi.guestStates(
    asked.map((item) => ({ id: item.id, token: item.stateToken })),
  );
  return { askedAt, states: new Map(items.map((item) => [item.id, item.state])) };
}

/** 받은 목록에서 승인 대기가 아닌 댓글의 번호(이 탭의 승인 대기 댓글이 처리되었는지 가른다) */
function settledIds(fetched: CommentView[] | undefined): Set<number> {
  const settled = new Set<number>();
  for (const comment of fetched ?? []) {
    for (const one of [comment, ...comment.replies]) {
      if (one.state !== 'PENDING') settled.add(one.id);
    }
  }
  return settled;
}

/** 고치기 폼이 시작하는 글과 버전 */
interface EditableComment {
  body: string;
  version: number;
}

function editable(comment: CommentView | undefined): EditableComment | null {
  return comment === undefined || comment.body === null || comment.version === null
    ? null
    : { body: comment.body, version: comment.version };
}

/** 목록에 본문까지 있는 댓글인지. 없거나 자리만 남았으면(승인 대기, 숨김, 삭제) 거짓 */
function hasBody(comment: CommentView | undefined): comment is CommentView {
  return comment !== undefined && comment.body !== null;
}

/** 고치기·답글 폼을 여는 댓글의 사본과 자리 */
function hold(items: CommentView[], id: number, target: string): HeldComment | null {
  for (const [rootIndex, root] of items.entries()) {
    if (root.id === id) return { comment: root, root, rootIndex, replyIndex: null, target };
    const replyIndex = root.replies.findIndex((one) => one.id === id);
    const comment = root.replies[replyIndex];
    if (comment !== undefined) return { comment, root, rootIndex, replyIndex, target };
  }
  return null;
}

/** 목록에서 빠졌거나 자리만 남은 댓글을 있던 자리에 사본으로 되살린다. 자리가 바뀌면 폼이 새로 그려져 쓴 글을 잃는다 */
function withHeld(items: CommentView[], held: HeldComment): CommentView[] {
  const { comment, root: heldRoot, rootIndex, replyIndex } = held;
  const restore = (one: CommentView): CommentView =>
    one.id === comment.id ? { ...comment, replies: one.replies } : one;
  if (findComment(items, comment.id) !== undefined) {
    return items.map((root) => ({ ...restore(root), replies: root.replies.map(restore) }));
  }
  if (replyIndex === null) return insertAt(items, rootIndex, { ...comment, replies: [] });
  if (items.some((root) => root.id === heldRoot.id)) {
    return items.map((root) =>
      root.id === heldRoot.id
        ? { ...root, replies: insertAt(root.replies, replyIndex, comment) }
        : root,
    );
  }
  return insertAt(items, rootIndex, { ...heldRoot, replies: [comment] });
}

function insertAt<Item>(items: Item[], index: number, item: Item): Item[] {
  return [...items.slice(0, index), item, ...items.slice(index)];
}

function findComment(items: CommentView[], id: number): CommentView | undefined {
  for (const comment of items) {
    if (comment.id === id) return comment;
    const reply = comment.replies.find((one) => one.id === id);
    if (reply !== undefined) return reply;
  }
  return undefined;
}

/** 지운 댓글 다음에 초점을 받을 댓글. 없으면 null(제목으로) */
function nextFocusAfter(items: CommentView[], id: number): number | null {
  const flat: number[] = [];
  for (const comment of items) {
    flat.push(comment.id);
    for (const reply of comment.replies) flat.push(reply.id);
  }
  const index = flat.indexOf(id);
  return index >= 0 && index + 1 < flat.length ? (flat[index + 1] ?? null) : null;
}

function authorName(comment: CommentView, t: Translate): string {
  if (comment.author.name !== null) return comment.author.name;
  return comment.author.kind === 'MEMBER' ? t('kasl.comment.withdrawn') : t('kasl.comment.title');
}

/** 가린 비회원 댓글의 폼이 목록에 알리는 것. `onDraft`와 `onClose`는 바뀌지 않는 함수여야 한다 */
interface HiddenEditPlace {
  onOpen: (id: number) => void;
  onDraft: (id: number, changed: boolean) => void;
  onClose: (id: number) => void;
  /** 닫은 뒤 초점을 댓글 제목으로 옮긴다. 연 버튼이 없는 자리(목록을 그리지 않는 자리)에만 있다 */
  focusTitle?: () => void;
}

interface ArticleProps {
  comment: CommentView;
  classNames: CommentClassNames;
  open: OpenForm | null;
  openForm: (kind: OpenForm['kind'], id: number) => void;
  closeForm: (key: string) => void;
  openReport: (comment: CommentView) => void;
  discard: DiscardGuard;
  triggers: RefObject<Map<string, HTMLButtonElement>>;
  canReply: boolean;
  /** 지금 보는 회원의 id. 비회원으로 보면 null */
  viewer: number | null;
  api: CommentApi;
  target: CommentTargetRef;
  policy: CommentPolicy;
  guestContact: GuestContact;
  onGuestContact: (contact: GuestContact) => void;
  onWritten: (receipt: CommentReceipt, sent: WrittenValues, parentId?: number) => void;
  onChanged: (id: number, receipt: CommentReceipt | 'deleted', body?: string) => void;
  /** 이 탭에만 있는 비회원 댓글인지(승인 대기이거나 관리자가 숨겼다) */
  local: boolean;
  /** 그 댓글에 이메일을 남겼는지 */
  localEmail: boolean;
  /** 고치거나 답글을 쓰는 사이 목록에서 빠져 폼 때문에만 남겨 둔 사본인지. 닫으면 목록에서 빠진다 */
  orphan: boolean;
  /** 이 탭의 댓글을 여기서는 더 고칠 수 없을 때: 빼고 까닭을 남긴다. 숨긴 댓글은 지우려는데 없을 때(`removed`)만 뺀다 */
  onGone: (id: number, removed?: boolean) => void;
  /** 다른 곳에서 먼저 고친 댓글의 지금 글과 버전을 다시 받는다 */
  onReload: (id: number) => Promise<EditableComment | null>;
  /** 회원으로 답글이나 수정을 쓰는 사이 로그인이 끝났는지 */
  signedOut: boolean;
  /** 답글을 쓰는 사이 등록할 수 없게 된 까닭. 등록할 수 있으면 없다 */
  replyBlocked: ReactNode;
  /** 답글이나 수정을 쓰던 회원과 같은 회원인지 몰라 쓴 글을 가릴지 */
  concealed: Concealment | null;
  /** 목록을 그리지 않는 자리에 폼만 남길 때. 댓글 대신 어느 댓글의 폼인지만 적는다. `editBlocked`는 고친 글을 저장할 수 없는 까닭 */
  unlisted?: { editBlocked: string | undefined } | undefined;
  /** 펼친 답글·수정 폼에 쓰던 것이 있는지를 알린다. 바뀌지 않는 함수여야 한다 */
  onOpenDraft: (draft: WriteDraft | null) => void;
  hiddenEdit: HiddenEditPlace;
  /** 그 까닭을 풀고 쓴 답글을 그대로 등록할 수 있는 길 */
  resume: WriteResume | undefined;
  /** 내 원 댓글의 답글 알림을 켜고 끈다. 답글이거나 내 정보에서 모두 꺼 두었으면 없다 */
  onToggleNotice?: ((id: number, enabled: boolean) => Promise<void>) | undefined;
  /** 방금 이 댓글의 알림을 켜거나 끈 결과. 낭독기에는 목록이 알린다 */
  noticeResult: ChangeResult | null;
}

/**
 * 알림을 켜고 끄는 버튼. 상태는 글자가 말하고(끄기·켜기), 저장한 뒤에 글자가 바뀐다. 버튼은 그 자리에 남아 초점을 잃지 않으며, 보내는
 * 동안에는 `disabled` 대신 `aria-disabled`로 다시 누르지 못하게 한다.
 */
function NoticeToggle({
  on,
  onToggle,
  classNames,
  children,
}: {
  on: boolean;
  onToggle: (enabled: boolean) => Promise<void>;
  classNames: CommentClassNames;
  children: ReactNode;
}) {
  const [busy, setBusy] = useState(false);
  return (
    <button
      type="button"
      className={classNames.actionButton}
      aria-disabled={busy ? true : undefined}
      data-kasl-comment-notice={on ? 'on' : 'off'}
      onClick={() => {
        if (busy) return;
        setBusy(true);
        void onToggle(!on).finally(() => {
          setBusy(false);
        });
      }}
    >
      {children}
    </button>
  );
}

/** 답글을 쓰는 사이 목록에서 빠진 원 댓글의 자리. 관리자가 가렸을 수 있으므로 내용은 보이지 않고, 쓴 답글이 남아 있다고 알린다 */
function ReplyParentGone({ id, classNames }: { id: number; classNames: CommentClassNames }) {
  const t = useCommentT();
  const text = t('kasl.comment.reply.parentGone');
  useEffect(() => {
    announce(text);
  }, [text]);
  return (
    <p
      id={`comment-${id}`}
      tabIndex={-1}
      className={classNames.notice}
      data-kasl-comment-parent-gone=""
    >
      <ToneIcon tone="info" />
      {text}
    </p>
  );
}

/**
 * 목록을 그리지 않는 자리에 남긴 답글·수정 폼이 어느 댓글의 것인지. 작성자 이름과 등록 시각만 적고 댓글의 내용은 적지 않는다.
 * 수정은 댓글이 숨겨져 있어도 저장되므로 그렇다고 알린다. 등록하거나 저장할 수 없는 까닭은 폼이 알린다
 */
function UnlistedNote({
  edit,
  blocked,
  name,
  time,
  classNames,
}: {
  edit: boolean;
  /** 고친 글을 지금 저장할 수 없는지 */
  blocked: boolean;
  name: string;
  time: string;
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  const savable = edit && !blocked ? t('kasl.comment.unlisted.editSavable') : null;
  useEffect(() => {
    if (savable !== null) announce(savable);
  }, [savable]);
  return (
    <p className={classNames.notice} data-kasl-comment-unlisted="">
      <ToneIcon tone="info" />
      <span>
        {edit
          ? t('kasl.comment.unlisted.edit', { time })
          : t('kasl.comment.unlisted.reply', { name, time })}
        {savable !== null && ` ${savable}`}
      </span>
    </p>
  );
}

/** 댓글 하나(`article`). 자리만 남은 댓글은 한 줄이고 버튼이 없다 */
function CommentArticle({
  comment,
  classNames,
  open,
  openForm,
  closeForm,
  openReport,
  discard,
  triggers,
  canReply,
  viewer,
  api,
  target,
  policy,
  guestContact,
  onGuestContact,
  onWritten,
  onChanged,
  local,
  localEmail,
  orphan,
  onGone,
  onReload,
  signedOut,
  replyBlocked,
  concealed,
  unlisted,
  onOpenDraft,
  hiddenEdit,
  resume,
  onToggleNotice,
  noticeResult,
}: ArticleProps) {
  const t = useCommentT();
  const locale = useLocale();
  const to = useLocalePath();
  const member = viewer !== null;
  const inList = unlisted === undefined;
  const onEditDraft = useCallback(
    (changed: boolean) => {
      if (changed) onOpenDraft({ policy, memberId: viewer });
      // 목록이 없는 자리에서는 처음 글로 되돌려도 폼을 그대로 둔다: 쓰던 칸이 초점과 함께 사라지지 않게
      else if (inList) onOpenDraft(null);
    },
    [onOpenDraft, policy, viewer, inList],
  );
  const byId = `comment-${comment.id}-by`;
  // 승인 대기 원 댓글은 본인에게만 본문이 온다. 남에게는 본문 없이 오므로(답글이 있어 목록에 남은 것) 자리만 그린다
  // 개인정보 노출로 가린 댓글은 작성자 본인(회원)에게만 본문과 이유가 온다
  const exposureHidden = comment.state === 'HIDDEN' ? (comment.exposureHidden ?? null) : null;
  // 이 탭에서 쓴 비회원 댓글을 관리자가 숨겼다: 쓴 사람에게는 본문과 함께 그 사실을 알린다
  const localHidden = local && comment.state === 'HIDDEN';
  const placeholder =
    comment.state !== 'PUBLISHED' &&
    !(comment.state === 'PENDING' && comment.body !== null) &&
    !localHidden &&
    exposureHidden === null;
  if (placeholder) {
    // 가린 비회원 댓글: 작성자가 비밀번호로 열어 고칠 수 있다(이유는 연 뒤에만 보인다)
    if (comment.state === 'HIDDEN' && comment.author.kind === 'GUEST' && !member) {
      return (
        <GuestHiddenComment
          comment={comment}
          api={api}
          policy={policy}
          classNames={classNames}
          discard={discard}
          unlisted={unlisted}
          place={hiddenEdit}
          onDone={(receipt, body) => {
            onChanged(comment.id, receipt, body);
          }}
        />
      );
    }
    // 기관 요청으로 가린 댓글은 근거와 이의 방법을 알린다
    const legal = comment.state === 'BLOCKED' ? legalBlockBasis(comment.blockBasis) : null;
    return (
      <p id={`comment-${comment.id}`} tabIndex={-1} className={classNames.placeholder}>
        {legal !== null
          ? t(`kasl.comment.placeholder.legal.${legal}`)
          : t(
              `kasl.comment.placeholder.${comment.state as 'DELETED' | 'HIDDEN' | 'BLOCKED' | 'REMOVED' | 'PENDING'}`,
            )}
      </p>
    );
  }
  const name = authorName(comment, t);
  const draft = { guard: discard, place: OPEN_PLACE };
  const isOpen = (kind: OpenForm['kind']) => open?.kind === kind && open.id === comment.id;
  // 사본만 남은 댓글의 폼을 닫으면 댓글도 사라진다: 연 버튼 대신 다음 댓글로 초점을 옮기고 까닭을 남긴다
  const close = (kind: OpenForm['kind']) => {
    if (orphan) onGone(comment.id);
    else closeForm(`${kind}-${comment.id}`);
  };
  const toggle = (kind: OpenForm['kind']) => {
    if (isOpen(kind)) {
      discard.confirm(() => {
        close(kind);
      }, OPEN_PLACE);
    } else openForm(kind, comment.id);
  };
  const trigger = (kind: OpenForm['kind'] | 'report') => (element: HTMLButtonElement | null) => {
    if (element === null) triggers.current.delete(`${kind}-${comment.id}`);
    else triggers.current.set(`${kind}-${comment.id}`, element);
  };
  const mine = comment.mine === true;
  const guestOwned = comment.author.kind === 'GUEST';
  const canManage = mine || (guestOwned && !member);
  const canReport = !mine && !orphan && comment.state === 'PUBLISHED';
  // 동작 이름의 작성자 이름은 굵게 그린다(이름과 "님"을 붙여 쓰므로 글자 효과로 이름임을 드러낸다)
  const named = (key: NamedKey) => (
    <NamedText
      format={(value) => t(key, { name: value })}
      name={name}
      className={classNames.actionName}
    />
  );
  return (
    <>
      {!inList ? (
        concealed === null && (
          <UnlistedNote
            edit={isOpen('edit')}
            blocked={unlisted.editBlocked !== undefined || signedOut}
            name={name}
            time={formatDateTime(comment.createdAt, locale)}
            classNames={classNames}
          />
        )
      ) : orphan && concealed !== null ? null : orphan && isOpen('reply') ? (
        <ReplyParentGone id={comment.id} classNames={classNames} />
      ) : (
        <article
          id={`comment-${comment.id}`}
          tabIndex={-1}
          aria-labelledby={byId}
          className={classNames.article}
          data-kasl-comment={comment.state}
        >
          <header className={classNames.header}>
            <span id={byId} className={classNames.author}>
              {name}
            </span>{' '}
            <span className={classNames.tag}>
              {t(`kasl.comment.kind.${comment.author.kind as 'GUEST' | 'MEMBER' | 'ADMIN'}`)}
            </span>{' '}
            {comment.state === 'PENDING' && (
              <span className={classNames.tag}>
                {t(local ? 'kasl.comment.guestPending.tag' : 'kasl.comment.pending')}
              </span>
            )}
            {localHidden && (
              <span className={classNames.tag}>{t('kasl.comment.guestPending.hiddenTag')}</span>
            )}{' '}
            <time dateTime={comment.createdAt} className={classNames.time}>
              {formatDateTime(comment.createdAt, locale)}
            </time>
            {comment.edited && <span className={classNames.tag}> {t('kasl.comment.edited')}</span>}
            {/* 내 댓글을 관리하는 동작(고치기·지우기)은 작성자 줄 끝에, 남의 댓글에 하는 동작(답글·신고)은 본문 아래에 둔다 */}
            {canManage && (
              <span className={classNames.ownActions} data-kasl-comment-own="">
                {typeof comment.replyNotice === 'boolean' && onToggleNotice !== undefined && (
                  <NoticeToggle
                    on={comment.replyNotice}
                    onToggle={(enabled) => onToggleNotice(comment.id, enabled)}
                    classNames={classNames}
                  >
                    {named(
                      comment.replyNotice
                        ? 'kasl.comment.action.noticeOff'
                        : 'kasl.comment.action.noticeOn',
                    )}
                  </NoticeToggle>
                )}
                {(comment.state === 'PUBLISHED' ||
                  (local && !localHidden) ||
                  exposureHidden !== null) && (
                  <button
                    type="button"
                    ref={trigger('edit')}
                    aria-expanded={isOpen('edit')}
                    className={classNames.actionButton}
                    onClick={() => {
                      toggle('edit');
                    }}
                  >
                    {named('kasl.comment.action.edit')}
                  </button>
                )}
                {!orphan && (
                  <button
                    type="button"
                    ref={trigger('delete')}
                    aria-expanded={mine ? undefined : isOpen('delete')}
                    className={classNames.actionButton}
                    onClick={() => {
                      toggle('delete');
                    }}
                  >
                    {named('kasl.comment.action.delete')}
                  </button>
                )}
              </span>
            )}
          </header>
          {exposureHidden !== null && (
            <ExposureHiddenNote notice={exposureHidden} classNames={classNames} />
          )}
          {comment.body !== null && <BodyText text={comment.body} className={classNames.body} />}
          {local && (
            <p className={classNames.help} data-kasl-comment-local="">
              {t(
                localHidden
                  ? localEmail
                    ? 'kasl.comment.guestPending.hiddenNoteEmail'
                    : 'kasl.comment.guestPending.hiddenNote'
                  : localEmail
                    ? 'kasl.comment.guestPending.noteEmail'
                    : 'kasl.comment.guestPending.note',
              )}{' '}
              {/* 창을 닫은 뒤의 삭제는 비회원 요구 창구로 바로 잇는다 */}
              <Link to={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
                {t('kasl.comment.guestPending.requestLink')}
              </Link>
            </p>
          )}
          {(canReply || canReport) && (
            <footer className={classNames.footer}>
              {canReply && (
                <button
                  type="button"
                  ref={trigger('reply')}
                  aria-expanded={isOpen('reply')}
                  className={classNames.actionButton}
                  onClick={() => {
                    toggle('reply');
                  }}
                >
                  {named('kasl.comment.action.reply')}
                </button>
              )}
              {canReport && (
                <button
                  type="button"
                  ref={trigger('report')}
                  aria-haspopup="dialog"
                  className={classNames.actionButton}
                  onClick={() => {
                    openReport(comment);
                  }}
                >
                  {named('kasl.comment.action.report')}
                </button>
              )}
            </footer>
          )}
          {noticeResult !== null && (
            <p
              className={noticeResult.tone === 'danger' ? classNames.alert : classNames.status}
              data-kasl-comment-notice-result=""
            >
              <ToneIcon tone={noticeResult.tone} />
              {noticeResult.text}
            </p>
          )}
        </article>
      )}
      {isOpen('reply') && (
        <WriteForm
          api={api}
          target={target}
          policy={policy}
          memberId={viewer}
          parentId={comment.id}
          signedOut={signedOut}
          blocked={replyBlocked}
          concealed={concealed}
          resume={resume}
          heading={named('kasl.comment.action.reply')}
          focusOnMount
          classNames={classNames}
          onWritten={(receipt, sent) => {
            onWritten(receipt, sent, comment.id);
          }}
          guestContact={guestContact}
          onGuestContact={onGuestContact}
          draft={draft}
          onDraft={onOpenDraft}
          onCancel={() => {
            closeForm(`reply-${comment.id}`);
          }}
        />
      )}
      {isOpen('edit') && (
        <EditForm
          comment={comment}
          // 로그인이 끝나 내 댓글인지 알 수 없게 되어도 회원 댓글에 비밀번호를 묻지 않는다
          member={!guestOwned}
          signedOut={signedOut}
          blocked={unlisted?.editBlocked}
          concealed={concealed}
          onDraft={onEditDraft}
          api={api}
          maxLength={policy.maxLength}
          classNames={classNames}
          onDone={(receipt, body) => {
            onChanged(comment.id, receipt, body);
          }}
          onReload={() => onReload(comment.id)}
          onGone={
            local
              ? () => {
                  onGone(comment.id);
                }
              : undefined
          }
          draft={draft}
          onCancel={() => {
            close('edit');
          }}
        />
      )}
      {isOpen('delete') && mine && (
        <DeleteDialog
          remove={() => api.deleteMember(comment.id)}
          onDeleted={() => {
            onChanged(comment.id, 'deleted');
          }}
          onCancel={() => {
            closeForm(`delete-${comment.id}`);
          }}
          classNames={classNames}
        />
      )}
      {isOpen('delete') && !mine && (
        <GuestDeleteForm
          comment={comment}
          api={api}
          classNames={classNames}
          onDone={() => {
            onChanged(comment.id, 'deleted');
          }}
          onGone={
            local
              ? () => {
                  onGone(comment.id, true);
                }
              : undefined
          }
          onCancel={() => {
            closeForm(`delete-${comment.id}`);
          }}
        />
      )}
    </>
  );
}

/** 이 탭의 승인 대기 댓글을 관리자가 이미 숨기거나 지웠다(404), 또는 지금 고칠 수 없는 상태다(409) */
function settledByAdmin(error: unknown): boolean {
  return isApiError(error, 'not-found') || isApiError(error, 'conflict');
}

interface EditValues {
  password: string;
  body: string;
}

/**
 * 고치기: 비회원은 비밀번호와 새 본문, 회원은 새 본문. 개인정보로 보이는 글은 첫 작성 폼과 같은 경고를 보이고,
 * [그대로 저장]을 눌러야 저장한다. 그러면 서버가 승인 대기로 보낸다.
 * 개인정보 노출로 가린 댓글을 작성자가 고치면 가린 채로 남고 관리자가 확인한 뒤 다시 보인다(받은 상태가 `HIDDEN`).
 * 내 정보의 "내가 쓴 댓글"도 이 폼을 쓴다.
 * 다른 탭이나 기기에서 먼저 고쳤으면(409 `conflict`) 쓴 글은 칸에 남기고 까닭을 알린다. [최신 내용 다시 불러오기]를 누를 때만 지금 글로 바꾼다.
 * 다시 받아 보니 이제 고칠 수 없는 댓글이면(승인 대기로 바뀜, 관리자가 처리함) 쓴 글을 남긴 채 저장을 막고 까닭을 알린다. 이 폼을 그리는 쪽은
 * 목록에서 빠진 댓글도 폼이 닫힐 때까지 남겨 둔다.
 */
export function EditForm({
  comment,
  member,
  api,
  maxLength,
  initialPassword = '',
  signedOut = false,
  concealed = null,
  blocked,
  onDraft,
  classNames,
  onDone,
  onReload,
  onGone,
  draft,
  onCancel,
}: {
  comment: { id: number; body: string | null; version: number | null };
  member: boolean;
  api: CommentApi;
  maxLength: number;
  /** 비회원이 비밀번호로 이미 연 댓글이면 그 비밀번호 */
  initialPassword?: string;
  /** 회원 댓글을 고치는 사이 로그인이 끝났는지. 저장하려다 스스로 안 것(401)과 같은 안내를 보인다 */
  signedOut?: boolean;
  /** 고치던 회원과 같은 회원인지 몰라 고친 글을 가릴지. 지우지는 않는다 */
  concealed?: Concealment | null;
  /** 지금 저장할 수 없는 까닭. 고친 글은 칸에 남기고 저장을 막는다 */
  blocked?: ReactNode;
  /** 고친 내용이 있는지를 알린다. 바뀌지 않는 함수여야 한다 */
  onDraft?: ((changed: boolean) => void) | undefined;
  classNames: CommentClassNames;
  onDone: (receipt: CommentReceipt, body: string) => void;
  /** 이 댓글의 지금 글과 버전을 다시 받는다. 이제 고칠 수 없으면 null, 다시 받지 못하면 던진다 */
  onReload: () => Promise<EditableComment | null>;
  onGone?: (() => void) | undefined;
  /** 고친 내용이 있을 때 닫기 전에 묻는 쪽 */
  draft: DraftPlace;
  /** 닫는다. 고친 내용이 있으면 이 폼이 먼저 묻는다 */
  onCancel: () => void;
}) {
  const t = useCommentT();
  const locale = useLocale();
  // 이 폼의 글이 시작한 버전. 목록이 뒤에서 새로 와도 바꾸지 않는다: 바꾸면 못 본 수정을 덮어쓴다
  const [version, setVersion] = useState(comment.version);
  const [reloadFailed, setReloadFailed] = useState(false);
  const [reloaded, setReloaded] = useState(false);
  // 이 탭에서는 더 저장할 수 없다(다른 탭에서 먼저 고쳤거나 관리자가 처리했다). 쓴 글은 남겨 복사하게 한다
  const [stale, setStale] = useState(false);
  const bodyInput = useRef<HTMLElement | null>(null);
  const focusBody = () => {
    if (bodyInput.current !== null) focusByCode(bodyInput.current);
  };
  // 쓴 글을 바로 복사할 수 있게 본문 칸으로 옮긴다(누른 [최신 내용 다시 불러오기]는 사라진다)
  const becomeStale = () => {
    setStale(true);
    focusBody();
  };
  const personal = usePersonalDataCheck();
  const lost = useLostSession();
  const hinted = useMemberHint();
  const unagreed = useMemberTermsUnagreed();
  // 저장이 바뀐 이용약관에 동의하지 않아 거절되었는지
  const [termsRefused, setTermsRefused] = useState(false);
  // 로그인이 끝난 뒤 다시 로그인했더니 동의해야 하는 것도 같은 안내다. 동의하면 거둔다
  const termsNeeded = member && unagreed && (termsRefused || (signedOut && hinted));
  const form = useForm<EditValues>({
    initialValues: { password: initialPassword, body: comment.body ?? '' },
    confirmOnly: ['password'],
    validate: (values) => {
      const errors: { -readonly [Name in keyof EditValues]?: string } = {};
      const length = lengthOf(values.body.trim());
      if (length < 1 || length > maxLength) {
        errors.body = t('kasl.comment.error.bodyLength', { max: maxLength });
      }
      if (!member && values.password === '')
        errors.password = t('kasl.comment.error.passwordRequired');
      return errors;
    },
    onSubmit: async (values) => {
      const personalDataConfirmed = personal.take();
      setReloadFailed(false);
      setReloaded(false);
      lost.clear();
      setTermsRefused(false);
      const edit = { body: values.body, version, personalDataConfirmed };
      try {
        const receipt = member
          ? await api.editMember(comment.id, edit)
          : await api.editGuest(comment.id, { password: values.password, ...edit });
        personal.clear();
        onDone(receipt, values.body);
        return undefined;
      } catch (error) {
        if (personal.warned(error)) return {};
        if (member && lost.found(error)) return {};
        if (member && isTermsAgreementRequired(error)) {
          setMemberTermsUnagreed(true);
          setTermsRefused(true);
          return {};
        }
        // 다른 회원이 로그인했으면 내 댓글이 아니라서 없다고 한다: 목록을 다시 받아 지금 누구인지 안다
        if (member && isApiError(error, 'not-found')) void onReload().catch(() => undefined);
        if (onGone !== undefined && settledByAdmin(error)) {
          if (isApiError(error, 'not-found')) {
            onGone();
            return undefined;
          }
          // 관리자가 그사이 공개한 댓글은 목록에 있다: 쓴 글을 남기고 아래의 먼저 고친 댓글처럼 다룬다. 목록에 없으면 관리자가 숨겼거나
          // 다른 탭에서 먼저 고친 것이다(서버의 답으로는 가를 수 없다): 폼을 닫지 않고 두 까닭을 모두 알린다
          if ((await onReload().catch(() => undefined)) === null) {
            becomeStale();
            return {};
          }
        }
        const fields = fieldErrorsFromApi<EditValues>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  // 내 정보에서는 그 화면이 다른 폼과 모아 한 번에 묻는다
  const collected = useReportUnsaved(form.changed);
  useLeaveConfirm(form.changed && !collected, t('kasl.comment.leave.edit'), {});
  useDraft(draft, form.changed, t('kasl.comment.discard.edit'), bodyInput);
  const { changed } = form;
  useLayoutEffect(() => {
    onDraft?.(changed);
  }, [changed, onDraft]);
  useLayoutEffect(
    () => () => {
      onDraft?.(false);
    },
    [onDraft],
  );
  const isBlocked = blocked !== undefined;
  const formElement = useRef<HTMLFormElement>(null);
  useConcealedFocus(formElement, concealed !== null);
  const conflict = !stale && hasProblemCode(form.submitError, 'conflict');
  const reload = async () => {
    const latest = await onReload().catch(() => undefined);
    if (latest === undefined) {
      setReloadFailed(true);
      return;
    }
    if (latest === null) {
      becomeStale();
      return;
    }
    setVersion(latest.version);
    form.reset({ ...form.values, body: latest.body });
    setReloaded(true);
    announce(t('kasl.comment.conflict.reloaded'));
    focusBody();
  };
  // 더 저장할 수 없으면 취소할 때 이 탭의 기록도 치우고 까닭을 목록 위에 남긴다
  const cancel = () => {
    draft.guard.confirm(stale && onGone !== undefined ? onGone : onCancel, draft.place);
  };
  const body = form.field('body');
  const alerted = isBlocked || stale || termsNeeded || form.submitError !== null;
  const failure =
    form.submitError === null ? '' : describeCommentFailure(form.submitError, t, locale);
  return (
    <>
      {concealed !== null && concealed.notice !== null && (
        <div {...CONCEALED_NOTICE}>{concealed.notice}</div>
      )}
      <form
        ref={formElement}
        noValidate
        {...concealedProps(concealed)}
        className={concealedProps(concealed).hidden ? undefined : classNames.form}
        onSubmit={(event) => {
          if (stale || isBlocked) event.preventDefault();
          else form.handleSubmit(event);
        }}
        data-kasl-comment-edit=""
      >
        <h3 className={classNames.sectionTitle}>{t('kasl.comment.form.editTitle')}</h3>
        {!member && (
          <PasswordField
            {...form.field('password')}
            label={t('kasl.comment.field.currentPassword')}
            autoComplete="current-password"
            classNames={classNames}
          />
        )}
        <BodyField
          {...body}
          inputRef={(element) => {
            body.inputRef(element);
            bodyInput.current = element;
          }}
          label={t('kasl.comment.field.body')}
          max={maxLength}
          classNames={classNames}
          focusOnMount={member || initialPassword !== ''}
          onEscape={cancel}
        />
        <PersonalDataWarning check={personal} edit classNames={classNames} />
        <p role="alert" className={alerted ? classNames.alert : undefined}>
          {alerted ? <ToneIcon tone="danger" /> : null}
          {isBlocked ? (
            <span>
              {blocked} {t('kasl.comment.write.kept.edit')}
            </span>
          ) : stale ? (
            t('kasl.comment.guestPending.stale')
          ) : termsNeeded ? (
            <span>
              <TermsLink
                classNames={classNames}
                message={t('kasl.comment.terms.refused.edit')}
                newWindow
              />{' '}
              {t('kasl.comment.write.keptUntilTerms.edit')}
            </span>
          ) : !conflict ? (
            failure
          ) : reloadFailed ? (
            t('kasl.comment.conflict.reloadFailed')
          ) : (
            `${failure} ${t('kasl.comment.conflict.body')}`
          )}
        </p>
        {member && !termsNeeded && (signedOut || lost.shown) && (
          <SignedOutNotice
            key={lost.times}
            message={t('kasl.comment.signedOut.edit')}
            classNames={classNames}
          />
        )}
        {reloaded && (
          <p className={classNames.status}>
            <ToneIcon tone="info" />
            {t('kasl.comment.conflict.reloaded')}
          </p>
        )}
        {conflict && (
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={() => {
                void reload();
              }}
            >
              {t('kasl.comment.conflict.reload')}
            </button>
          </p>
        )}
        <p className={classNames.actions}>
          <SubmitButton submitting={form.submitting || stale || isBlocked} classNames={classNames}>
            {t('kasl.comment.save')}
          </SubmitButton>
          <button type="button" className={classNames.secondaryButton} onClick={cancel}>
            {t('kasl.comment.action.cancel')}
          </button>
        </p>
      </form>
    </>
  );
}

/**
 * 가린 비회원 댓글의 자리. 작성자라면 [내가 쓴 댓글이면 비밀번호로 열기]로 비밀번호를 넣어 본문과 가린 이유를 보고 고친다
 * (`POST …/{id}/own`). 개인정보 노출로 가린 댓글이 아니면 서버가 409로 알리고 열지 않는다. 비밀번호 확인은 고치기·지우기와 같다.
 * 고치는 사이 목록을 그리지 않게 되면(`unlisted`) 본문과 이유는 거두고 고치던 폼만 남긴다.
 */
function GuestHiddenComment({
  comment,
  api,
  policy,
  classNames,
  discard,
  unlisted,
  place,
  onDone,
}: {
  comment: CommentView;
  api: CommentApi;
  policy: CommentPolicy;
  classNames: CommentClassNames;
  discard: DiscardGuard;
  unlisted: ArticleProps['unlisted'];
  place: HiddenEditPlace;
  onDone: (receipt: CommentReceipt, body: string) => void;
}) {
  const t = useCommentT();
  const locale = useLocale();
  const panelId = useId();
  const [opened, setOpened] = useState(false);
  const [own, setOwn] = useState<{ comment: OwnComment; password: string } | null>(null);
  const form = useForm<{ password: string }>({
    initialValues: { password: '' },
    validate: (values) =>
      values.password === '' ? { password: t('kasl.comment.error.passwordRequired') } : {},
    onSubmit: async (values) => {
      try {
        setOwn({
          comment: await api.ownGuest(comment.id, values.password),
          password: values.password,
        });
        return undefined;
      } catch (error) {
        const fields = fieldErrorsFromApi<{ password: string }>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  // 폼을 열면 비밀번호 칸으로, 닫거나 취소하면 연 버튼으로 초점을 옮긴다: 누른 [취소]는 사라진다 (KWCAG 6.1.2)
  const opener = useRef<HTMLButtonElement>(null);
  const passwordInput = useRef<HTMLElement | null>(null);
  const focusAfterRender = useFocusAfterRender();
  const { id } = comment;
  const { onDraft, onClose } = place;
  const inList = unlisted === undefined;
  const onEditDraft = useCallback(
    (changed: boolean) => {
      // 목록이 없는 자리에서는 처음 글로 되돌려도 폼을 그대로 둔다: 쓰던 칸이 초점과 함께 사라지지 않게
      if (changed || inList) onDraft(id, changed);
    },
    [onDraft, id, inList],
  );
  // 다른 글로 옮기거나 댓글이 목록에서 빠져 폼이 사라지면 남길 것도 없다
  useEffect(
    () => () => {
      onClose(id);
    },
    [onClose, id],
  );
  const close = () => {
    setOpened(false);
    setOwn(null);
    onClose(id);
  };
  const cancel = () => {
    close();
    if (place.focusTitle === undefined) focusAfterRender(opener);
    else place.focusTitle();
  };
  const draft = { guard: discard, place: `hidden-${comment.id}` };
  const password = form.field('password');
  return (
    <div id={`comment-${comment.id}`} tabIndex={-1} data-kasl-comment-guest-hidden="">
      {inList ? (
        <p className={classNames.placeholder}>{t('kasl.comment.placeholder.HIDDEN')}</p>
      ) : (
        <UnlistedNote
          edit
          blocked={unlisted.editBlocked !== undefined}
          name={authorName(comment, t)}
          time={formatDateTime(comment.createdAt, locale)}
          classNames={classNames}
        />
      )}
      {inList && (
        <button
          ref={opener}
          type="button"
          aria-expanded={opened}
          aria-controls={panelId}
          className={classNames.actionButton}
          onClick={() => {
            if (opened) {
              discard.confirm(cancel, draft.place);
              return;
            }
            setOpened(true);
            place.onOpen(id);
            focusAfterRender(passwordInput);
          }}
        >
          {t('kasl.comment.exposureHidden.open')}
        </button>
      )}
      <div id={panelId} hidden={!opened}>
        {opened && own === null && (
          <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
            <p className={classNames.help}>{t('kasl.comment.exposureHidden.openHelp')}</p>
            <PasswordField
              {...password}
              inputRef={(element) => {
                password.inputRef(element);
                passwordInput.current = element;
              }}
              label={t('kasl.comment.field.currentPassword')}
              autoComplete="current-password"
              classNames={classNames}
            />
            <p role="alert" className={form.submitError === null ? undefined : classNames.alert}>
              {form.submitError !== null ? <ToneIcon tone="danger" /> : null}
              {form.submitError === null ? '' : describeCommentFailure(form.submitError, t, locale)}
            </p>
            <p className={classNames.actions}>
              <SubmitButton submitting={form.submitting} classNames={classNames}>
                {t('kasl.comment.exposureHidden.openSubmit')}
              </SubmitButton>
              <button type="button" className={classNames.secondaryButton} onClick={cancel}>
                {t('kasl.comment.action.cancel')}
              </button>
            </p>
          </form>
        )}
        {opened && own !== null && (
          <>
            {inList && (
              <ExposureHiddenNote notice={own.comment.exposureHidden} classNames={classNames} />
            )}
            {inList && <BodyText text={own.comment.body} className={classNames.body} />}
            <EditForm
              comment={{
                id: comment.id,
                body: own.comment.body,
                version: own.comment.version,
              }}
              member={false}
              api={api}
              maxLength={policy.maxLength}
              initialPassword={own.password}
              blocked={unlisted?.editBlocked}
              onDraft={onEditDraft}
              classNames={classNames}
              onDone={(receipt, body) => {
                close();
                onDone(receipt, body);
              }}
              onReload={async () => {
                const latest = await api.ownGuest(comment.id, own.password);
                setOwn({ comment: latest, password: own.password });
                return latest;
              }}
              draft={draft}
              onCancel={cancel}
            />
          </>
        )}
      </div>
    </div>
  );
}

/**
 * 비회원 지우기. 길이 둘이고 한 번에 하나만 보인다.
 *
 * - **비밀번호로 지우기**(처음): 댓글을 작성할 때 정한 비밀번호 하나만 받는다(`POST …/{id}/delete`).
 * - **이메일로 삭제 확인 링크 받기**: [비밀번호를 잊으셨나요?]로 바꾼다. 작성할 때 남긴 이메일 하나만 받고(`POST …/{id}/delete-link`)
 *   메일의 링크로 지운다(`/comment-delete`). 이메일을 남기지 않은 댓글은 이 길이 없다는 것을 안내한다(남겼는지는 화면이 알 수 없다:
 *   응답은 주소가 맞든 아니든 같다).
 *
 * 열리면 첫 칸으로, 길을 바꾸면 새 길의 첫 칸으로 초점을 옮긴다. 두 폼을 함께 보이면 둘 다 넣어야 하는 것처럼 보여 하나씩 보인다.
 */
function GuestDeleteForm({
  comment,
  api,
  classNames,
  onDone,
  onGone,
  onCancel,
}: {
  comment: CommentView;
  api: CommentApi;
  classNames: CommentClassNames;
  onDone: () => void;
  onGone?: (() => void) | undefined;
  onCancel: () => void;
}) {
  const t = useCommentT();
  const locale = useLocale();
  const to = useLocalePath();
  const [mode, setMode] = useState<'password' | 'link'>('password');
  const [sent, setSent] = useState(false);
  const passwordInput = useRef<HTMLElement | null>(null);
  const emailInput = useRef<HTMLElement | null>(null);
  // 처음 열릴 때도 첫 칸으로 옮긴다: 폼이 [삭제]에서 떨어진 댓글 아래에 생긴다
  const switched = useRef(true);
  const form = useForm<{ password: string }>({
    initialValues: { password: '' },
    validate: (values) =>
      values.password === '' ? { password: t('kasl.comment.error.passwordRequired') } : {},
    onSubmit: async (values) => {
      try {
        await api.deleteGuest(comment.id, values.password);
        onDone();
        return undefined;
      } catch (error) {
        if (onGone !== undefined && settledByAdmin(error)) {
          onGone();
          return undefined;
        }
        const fields = fieldErrorsFromApi<{ password: string }>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  const link = useForm<{ email: string }>({
    initialValues: { email: '' },
    validate: (values) =>
      values.email.trim() === '' ? { email: t('kasl.report.error.emailRequired') } : {},
    onSubmit: async (values) => {
      setSent(false);
      try {
        await api.requestDeleteLink(comment.id, values.email.trim(), locale);
        setSent(true);
        return undefined;
      } catch (error) {
        const fields = fieldErrorsFromApi<{ email: string }>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  // 폼을 열거나 길을 바꾸면 그 길의 첫 칸으로 초점을 옮긴다
  useLayoutEffect(() => {
    if (!switched.current) return;
    switched.current = false;
    const target = mode === 'link' ? emailInput.current : passwordInput.current;
    if (target !== null) focusByCode(target);
  }, [mode]);
  const switchTo = (next: 'password' | 'link') => {
    switched.current = true;
    setSent(false);
    setMode(next);
  };
  const password = form.field('password');
  const email = link.field('email');
  return (
    <div className={classNames.section} data-kasl-comment-delete={mode}>
      {mode === 'password' ? (
        <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
          {/* 확인 중인 댓글이 여럿이면 어느 댓글을 지우는지 제목에 적는다 */}
          <h3 className={classNames.sectionTitle}>
            {t('kasl.comment.action.delete', { name: authorName(comment, t) })}
          </h3>
          <PasswordField
            {...password}
            inputRef={(element) => {
              password.inputRef(element);
              passwordInput.current = element;
            }}
            label={t('kasl.comment.field.currentPassword')}
            autoComplete="current-password"
            classNames={classNames}
          />
          <p role="alert" className={form.submitError === null ? undefined : classNames.alert}>
            {form.submitError !== null ? <ToneIcon tone="danger" /> : null}
            {form.submitError === null ? '' : describeCommentFailure(form.submitError, t, locale)}
          </p>
          {/* [취소]가 먼저, 확인([삭제])이 끝: 확인 대화상자와 같은 차례 */}
          <p className={classNames.actions}>
            <button type="button" className={classNames.secondaryButton} onClick={onCancel}>
              {t('kasl.comment.action.cancel')}
            </button>
            <SubmitButton submitting={form.submitting} classNames={classNames}>
              {t('kasl.comment.confirmDelete')}
            </SubmitButton>
          </p>
          <p>
            <button
              type="button"
              className={classNames.link}
              onClick={() => {
                switchTo('link');
              }}
            >
              {t('kasl.comment.forgot')}
            </button>
          </p>
        </form>
      ) : (
        <form noValidate className={classNames.form} onSubmit={link.handleSubmit}>
          <h3 className={classNames.sectionTitle}>{t('kasl.comment.forgot.title')}</h3>
          <p className={classNames.help}>
            {t('kasl.comment.forgot.help')}{' '}
            <NewWindowLink href={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
              {t('kasl.comment.guestPending.requestLink')}
            </NewWindowLink>
          </p>
          <TextRow
            {...email}
            inputRef={(element) => {
              email.inputRef(element);
              emailInput.current = element;
            }}
            type="email"
            label={t('kasl.comment.forgot.email')}
            autoComplete="email"
            maxLength={254}
            classNames={classNames}
          />
          <p role="status" className={sent ? classNames.notice : undefined}>
            {sent ? <ToneIcon tone="info" /> : null}
            {sent ? t('kasl.comment.forgot.sent') : ''}
          </p>
          <p role="alert" className={link.submitError === null ? undefined : classNames.alert}>
            {link.submitError !== null ? <ToneIcon tone="danger" /> : null}
            {link.submitError === null ? '' : describeCommentFailure(link.submitError, t, locale)}
          </p>
          <p className={classNames.actions}>
            <button type="button" className={classNames.secondaryButton} onClick={onCancel}>
              {t('kasl.comment.action.cancel')}
            </button>
            <SubmitButton submitting={link.submitting} classNames={classNames}>
              {t('kasl.comment.forgot.send')}
            </SubmitButton>
          </p>
          <p>
            <button
              type="button"
              className={classNames.link}
              onClick={() => {
                switchTo('password');
              }}
            >
              {t('kasl.comment.forgot.back')}
            </button>
          </p>
        </form>
      )}
    </div>
  );
}
