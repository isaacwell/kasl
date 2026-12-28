import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type RefObject, useId, useLayoutEffect, useRef, useState } from 'react';
import { hasProblemCode, isSessionEnded } from '../api/errors.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { focusByCode, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import {
  CONCEALED_NOTICE,
  type Concealment,
  concealedProps,
  useConcealedFocus,
} from '../headless/a11y/concealment.ts';
import { isComposingKey } from '../headless/a11y/keys.ts';
import { useSteppedAnnounce } from '../headless/a11y/live-region.tsx';
import { useField, useForm } from '../headless/form.ts';
import { useLocale } from '../i18n/react.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { setMemberHint, useMemberHint } from '../site/member-hint.ts';
import {
  isTermsAgreementRequired,
  setMemberTermsUnagreed,
  useMemberTermsUnagreed,
} from '../site/member-terms.ts';
import {
  type CommentApi,
  type CommentPolicy,
  type CommentReceipt,
  type CommentTargetRef,
  COMMENTS_URL,
  MEMBER_COMMENTS_URL,
} from './api.ts';
import { type DraftPlace, useDraft } from './discard.ts';
import {
  type GuestContact,
  GuestDialog,
  type GuestRefusal,
  type GuestSubmission,
  type WrittenValues,
} from './GuestDialog.tsx';
import { LoginLink, SignedOutNotice, TermsLink } from './login-link.tsx';
import { useCommentT } from './messages/index.ts';
import {
  type CommentClassNames,
  SubmitButton,
  describeCommentFailure,
  lengthOf,
  personalDataKinds,
} from './parts.tsx';

const PERSONAL_KEYS = {
  RESIDENT_NUMBER: 'kasl.comment.personal.RESIDENT_NUMBER',
  FOREIGNER_NUMBER: 'kasl.comment.personal.FOREIGNER_NUMBER',
  PASSPORT_NUMBER: 'kasl.comment.personal.PASSPORT_NUMBER',
  DRIVER_LICENSE: 'kasl.comment.personal.DRIVER_LICENSE',
  CARD_NUMBER: 'kasl.comment.personal.CARD_NUMBER',
  ACCOUNT_NUMBER: 'kasl.comment.personal.ACCOUNT_NUMBER',
  PHONE: 'kasl.comment.personal.PHONE',
  EMAIL: 'kasl.comment.personal.EMAIL',
} as const;

/** 개인정보 종류의 이름. 모르는 종류(서버가 새로 더한 것)는 이름 그대로 */
export function personalLabel(kind: string, t: ReturnType<typeof useCommentT>): string {
  return Object.hasOwn(PERSONAL_KEYS, kind)
    ? t(PERSONAL_KEYS[kind as keyof typeof PERSONAL_KEYS])
    : kind;
}

/**
 * 개인정보 패턴 경고의 상태. 첫 작성 폼과 고치기 폼이 같이 쓴다.
 * 서버가 판정한다: 확인 없이 보낸 글에 패턴이 있으면 422 `comment-personal-data`로 종류를 알리고, 화면은 경고를 보인다.
 * 경고의 [그대로 보내기]·[그대로 저장]을 누르면 확인했다고 한 번 보내고, 서버는 그 글을 승인 대기로 받는다.
 */
export function usePersonalDataCheck() {
  const [kinds, setKinds] = useState<string[] | null>(null);
  const confirmed = useRef(false);
  return {
    /** 경고할 종류(경고가 없으면 `null`) */
    kinds,
    /** 이번에 보낼 때 넘길 확인 여부. 한 번 읽으면 다시 확인해야 한다 */
    take: () => {
      const value = confirmed.current;
      confirmed.current = false;
      return value;
    },
    /** 경고의 버튼을 눌렀다 */
    confirm: () => {
      confirmed.current = true;
    },
    /** 보내기의 오류가 개인정보 경고면 경고를 보이고 `true` */
    warned: (error: unknown) => {
      const found = personalDataKinds(error);
      if (found === null) return false;
      setKinds(found);
      return true;
    },
    clear: () => {
      setKinds(null);
      confirmed.current = false;
    },
  };
}

/**
 * 회원으로 보내려다 로그인이 끝난 것을 알았는지(401). 새 댓글·답글 폼과 고치기 폼이 같이 쓴다. 다른 창에서 다시 로그인하면 저절로 거둔다
 */
export function useLostSession() {
  const hinted = useMemberHint();
  const [state, setState] = useState({ lost: false, times: 0 });
  return {
    /** 로그인이 끝났다고 알릴지 */
    shown: state.lost && !hinted,
    /** 알린 횟수. 다시 눌러도 끝나 있으면 안내를 다시 읽게 하는 키다 */
    times: state.times,
    clear: () => {
      setState((current) => ({ ...current, lost: false }));
    },
    /** 보내기의 오류가 로그인이 끝난 것이면 회원 세션의 표시를 지우고(머리글도 로그아웃된 모양이 된다) `true` */
    found: (error: unknown) => {
      if (!isSessionEnded(error)) return false;
      setMemberHint(false);
      setState((current) => ({ lost: true, times: current.times + 1 }));
      return true;
    },
  };
}

/**
 * 개인정보 패턴 경고. 무엇이 걸렸는지와 그대로 보내면(고치기는 저장하면) 승인 대기가 된다는 것을 알리고,
 * 확인 버튼은 그 폼을 제출한다. 경고가 뜨면 초점을 경고 글로 옮긴다: 보내는 동안 제출 버튼이 잠겨 초점이 문서 처음으로
 * 떨어지기 때문이고, 초점을 받은 글이 읽히므로 `role="alert"`를 겹쳐 두지 않는다. 다음 Tab이 확인 버튼이다.
 * 초점을 확인 버튼에 바로 두지 않는 것은 Enter를 한 번 더 눌러 확인 없이 보내지 않게 하려는 것이다.
 */
export function PersonalDataWarning({
  check,
  edit,
  id,
  focusTarget,
  classNames,
}: {
  check: ReturnType<typeof usePersonalDataCheck>;
  /** 고치기 폼이면 "저장하면 승인 대기가 된다"로 알린다 */
  edit: boolean;
  /** 경고 글의 id. `focusTarget`의 설명으로 이을 때 준다 */
  id?: string | undefined;
  /**
   * 경고 글 대신 초점을 받을 칸. 비회원의 댓글은 대화상자가 닫히면서 경고가 뜨므로 고칠 칸으로 옮긴다. 그 칸의 `aria-describedby`가
   * 경고 글을 가리켜야 초점과 함께 읽힌다
   */
  focusTarget?: RefObject<HTMLElement | null>;
  classNames: CommentClassNames;
}) {
  const t = useCommentT();
  const message = useRef<HTMLParagraphElement | null>(null);
  // 경고를 받을 때마다(같은 종류여도 새 배열이다) 초점을 옮긴다
  useLayoutEffect(() => {
    const target = focusTarget?.current ?? message.current;
    if (check.kinds !== null && target !== null) focusByCode(target);
  }, [check.kinds, focusTarget]);
  if (check.kinds === null) return null;
  const kinds = check.kinds.map((kind) => personalLabel(kind, t)).join(', ');
  return (
    <div className={classNames.alert} data-kasl-comment-personal="">
      <ToneIcon tone="danger" />
      <div className={NOTICE_BODY_CLASS}>
        <p ref={message} id={id} tabIndex={-1}>
          {edit
            ? t('kasl.comment.personal.editWarning', { kinds })
            : t('kasl.comment.personal.warning', { kinds })}
        </p>
        <button type="submit" className={classNames.secondaryButton} onClick={check.confirm}>
          {edit ? t('kasl.comment.personal.save') : t('kasl.comment.personal.send')}
        </button>
      </div>
    </div>
  );
}

interface BodyFieldProps {
  label: string;
  value: string;
  onChange: (value: string) => void;
  error: string | undefined;
  inputRef: (element: HTMLElement | null) => void;
  max: number;
  classNames: CommentClassNames;
  focusOnMount?: boolean;
  onEscape?: (() => void) | undefined;
  /** 칸과 함께 읽힐 안내의 id(개인정보 경고 등) */
  describedBy?: readonly string[];
}

/**
 * 본문 칸: "1000자 중 120자"를 칸 아래에 늘 보이고 `aria-describedby`로 잇는다. 알림 영역으로는 남은 글자가 100·0일 때만 한 번 알린다
 * (매 글자 읽지 않는다). Esc로 폼을 닫을 수 있다(답글·고치기).
 */
function BodyField({
  label,
  value,
  onChange,
  error,
  inputRef,
  max,
  classNames,
  focusOnMount = false,
  onEscape,
  describedBy: extra = [],
}: BodyFieldProps) {
  const t = useCommentT();
  const field = useField({ error, required: true });
  const counterId = useId();
  const length = lengthOf(value);
  const own = useRef<HTMLTextAreaElement | null>(null);
  useSteppedAnnounce(length, [Math.max(0, max - 100), max], (step) =>
    step >= max
      ? t('kasl.comment.counter.full', { max })
      : t('kasl.comment.counter.near', { remaining: max - step }),
  );
  useLayoutEffect(() => {
    if (focusOnMount && own.current !== null) own.current.focus();
  }, [focusOnMount]);
  const describedBy = [field.controlProps['aria-describedby'], ...extra, counterId]
    .filter((id) => id !== undefined)
    .join(' ');
  return (
    <div className={classNames.field}>
      <label {...field.labelProps} className={classNames.label}>
        {label}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </label>
      <textarea
        {...field.controlProps}
        aria-describedby={describedBy}
        ref={(element) => {
          own.current = element;
          inputRef(element);
        }}
        name="body"
        rows={4}
        value={value}
        className={classNames.textarea ?? classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
        onKeyDown={(event) => {
          if (event.key === 'Escape' && !isComposingKey(event) && onEscape !== undefined) {
            event.preventDefault();
            onEscape();
          }
        }}
      />
      <p id={counterId} className={classNames.counter}>
        {t('kasl.comment.counter', { max, count: length })}
      </p>
      {error !== undefined && (
        <p {...field.errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

/**
 * 막힌 폼에서 무엇을 하고 돌아오면 쓴 글을 그대로 등록할 수 있는지: 다시 로그인(`login`), 비회원이 회원으로 로그인(`guest`. 계정이 없을 수
 * 있다), 바뀐 이용약관에 동의(`terms`)
 */
export type WriteResume = 'login' | 'guest' | 'terms';

/** 쓴 글이 남아 있다는 말과 다음에 할 일. 등록할 길이 없으면(`none`) 복사하라고 한다 */
const KEPT_KEYS = {
  none: ['kasl.comment.write.kept', 'kasl.comment.write.kept.reply'],
  login: ['kasl.comment.write.keptUntilLogin', 'kasl.comment.write.keptUntilLogin.reply'],
  guest: ['kasl.comment.write.keptForGuest', 'kasl.comment.write.keptForGuest.reply'],
  terms: ['kasl.comment.write.keptUntilTerms', 'kasl.comment.write.keptUntilTerms.reply'],
} as const;

export interface WriteFormProps {
  api: CommentApi;
  target: CommentTargetRef;
  policy: CommentPolicy;
  /** 회원으로 쓰면(회원 API) 그 회원의 id, 비회원이면 null */
  memberId: number | null;
  /** 답글이면 원 댓글 */
  parentId?: number | undefined;
  /** 폼의 제목(답글은 "홍길동의 댓글에 답글", 이름을 굵게) */
  heading: ReactNode;
  /** 답글 폼은 열면 본문 칸으로 초점이 간다 */
  focusOnMount?: boolean;
  classNames: CommentClassNames;
  /** 보낸 값(이 탭의 승인 대기 댓글에 쓴다)과 함께 부른다 */
  onWritten: (receipt: CommentReceipt, sent: WrittenValues) => void;
  onCancel?: (() => void) | undefined;
  /** 닫을 수 있는 폼(답글)이면 쓰던 내용이 있을 때 닫기 전에 묻는 쪽 */
  draft?: DraftPlace | undefined;
  /** 한 화면의 폼(새 댓글, 답글)이 함께 쓰는 비회원의 닉네임과 이메일. 없으면 이 폼 안에서만 기억한다 */
  guestContact?: GuestContact | undefined;
  onGuestContact?: ((contact: GuestContact) => void) | undefined;
  /** 폼 위의 상태 문단(승인 대기 안내가 여기로 초점을 받는다) */
  statusRef?: RefObject<HTMLParagraphElement | null>;
  status?: string | null;
  /**
   * 지금 등록할 수 없는 까닭. 쓰는 사이 등록할 수 없게 되면 준다: 쓴 글은 칸에 남기고 등록을 막으며 까닭을 알린다(더 저장할 수 없는
   * 고치기 폼과 같다). 초점은 옮기지 않는다: 누른 것이 아니라 뒤에서 바뀐 것이다
   */
  blocked?: ReactNode;
  /**
   * 쓴 글을 가릴지. 앞서 쓰던 회원과 같은 회원인지 모르는 동안이다: 다른 회원이면 앞사람의 글이 보이면 안 되고, 같은 회원이면 글을
   * 잃으면 안 되므로 지우지 않고 가린다
   */
  concealed?: Concealment | null | undefined;
  /** `blocked`를 풀고 쓴 글을 그대로 등록할 수 있는 길. 없으면(관리자가 닫음 등) 복사하라고 한다 */
  resume?: WriteResume | undefined;
  /** 회원으로 쓰는 사이 로그인이 끝났는지. 등록할 수 있으면 회원으로 등록하는 길과 비회원으로 등록하는 길을 함께 알린다 */
  signedOut?: boolean;
  /** 쓰던 내용이 있는지를 알린다. 있으면 이 폼을 그대로 다시 그리는 데 필요한 값을 준다. 바뀌지 않는 함수여야 한다 */
  onDraft?: ((draft: WriteDraft | null) => void) | undefined;
  children?: ReactNode;
}

/** 쓰던 새 댓글이 있는 폼의 규칙과 작성자 종류. 목록을 잃어도(글이 없어짐 등) 이 값으로 폼을 그대로 그린다 */
export interface WriteDraft {
  policy: CommentPolicy;
  memberId: number | null;
}

/**
 * 댓글·답글 쓰기 폼. 글 아래에는 댓글 칸과 등록 버튼만 있다.
 *
 * - 회원은 등록 버튼을 누르면 바로 등록한다.
 * - 비회원은 댓글 내용을 먼저 검사하고, 통과하면 대화상자(`GuestDialog`)에서 닉네임·비밀번호·선택 이메일을 받는다.
 * - 댓글 내용의 문제(길이, 개인정보로 보이는 글)는 고칠 수 있는 이 폼에서 알린다. 서버가 대화상자에서 보낸 뒤에 알려 주면 대화상자를
 *   닫고 댓글 칸으로 초점을 옮긴다. 대화상자에 적은 값은 남는다.
 * - 개인정보로 보이는 글은 [그대로 보내기]를 누르면 승인 대기로 받는다(`usePersonalDataCheck`·`PersonalDataWarning`. 고치기 폼도 같은
 *   것을 쓴다). 비회원은 적어 둔 값으로 대화상자가 다시 열려 바로 보낸다.
 * - 입력값은 성공했을 때만 비운다. 오류는 칸 옆에, 초점은 첫 오류 칸으로 간다.
 */
export function WriteForm({
  api,
  target,
  policy,
  memberId,
  parentId,
  heading,
  focusOnMount = false,
  classNames,
  onWritten,
  onCancel,
  draft,
  guestContact,
  onGuestContact,
  statusRef,
  status,
  blocked,
  concealed = null,
  resume,
  signedOut = false,
  onDraft,
  children,
}: WriteFormProps) {
  const member = memberId !== null;
  const t = useCommentT();
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const headingId = useId();
  const warningId = useId();
  const verifiedId = useId();
  const personal = usePersonalDataCheck();
  const lost = useLostSession();
  const unagreed = useMemberTermsUnagreed();
  // 회원의 등록이 바뀐 이용약관에 동의하지 않아 거절되었는지. 동의하면 안내를 거둔다
  const [termsRefused, setTermsRefused] = useState(false);
  // 비회원의 등록이 거절된 까닭(회원만 쓰는 글이 됨, 관리자가 닫음). 다시 받은 댓글 정책으로 폼이 막히면 그쪽이 까닭을 말한다
  const [guestRefusal, setGuestRefusal] = useState<GuestRefusal | null>(null);
  const queryClient = useQueryClient();
  // 비회원의 대화상자. 닫혀 있으면 null
  const [submission, setSubmission] = useState<GuestSubmission | null>(null);
  // 비회원의 대화상자에 적은 것도 앞사람의 것일 수 있다. 가리는 동안만 감추면 다시 열릴 때 확인을 마친 글이 저절로 보내지므로 닫는다
  if (concealed !== null && submission !== null) setSubmission(null);
  // 이메일 인증은 마쳤지만 댓글 내용 때문에 등록하지 못하고 돌아왔는지
  const [verified, setVerified] = useState(false);
  // [그대로 보내기]로 확인한 글. 이 글이 그대로면 대화상자에서 다시 보내도 같은 경고를 되풀이하지 않는다
  const confirmedBody = useRef<string | null>(null);
  const bodyInput = useRef<HTMLElement | null>(null);
  const submitButton = useRef<HTMLButtonElement>(null);
  const formElement = useRef<HTMLFormElement>(null);
  useConcealedFocus(formElement, concealed !== null);
  const focusAfterRender = useFocusAfterRender();

  const form = useForm<{ body: string }>({
    initialValues: { body: '' },
    validate: (values) => {
      const length = lengthOf(values.body.trim());
      return length < 1 || length > policy.maxLength
        ? { body: t('kasl.comment.error.bodyLength', { max: policy.maxLength }) }
        : {};
    },
    onSubmit: async (values) => {
      const confirmed = personal.take();
      lost.clear();
      setTermsRefused(false);
      setGuestRefusal(null);
      if (memberId === null) {
        if (confirmed) confirmedBody.current = values.body;
        else personal.clear();
        setVerified(false);
        setSubmission({
          personalDataConfirmed: confirmedBody.current === values.body,
          send: confirmed,
        });
        // 아직 등록하지 않았다
        return {};
      }
      try {
        const receipt = await api.createMember(
          {
            type: target.type,
            id: target.id,
            body: values.body,
            personalDataConfirmed: confirmed,
            // 쓰는 사이 다른 회원이 로그인했으면 서버가 등록하지 않는다
            writerId: memberId,
            ...(parentId === undefined ? {} : { parentId }),
          },
          apiUrl,
        );
        finish(receipt, {
          nickname: '',
          body: values.body,
          emailGiven: false,
          emailReused: false,
        });
        return undefined;
      } catch (error) {
        if (personal.warned(error)) return {};
        if (lost.found(error)) return {};
        if (isTermsAgreementRequired(error)) {
          setMemberTermsUnagreed(true);
          setTermsRefused(true);
          return {};
        }
        if (hasProblemCode(error, 'writer-changed')) {
          // 목록을 다시 받으면 지금 누구인지 알고, 앞 회원이 쓰던 것을 지운다
          void queryClient.invalidateQueries({ queryKey: [MEMBER_COMMENTS_URL] });
        }
        const fields = fieldErrorsFromApi<{ body: string }>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  // 비회원의 대화상자가 떠 있는 동안에도 댓글 칸에 글이 있으므로 이 하나가 함께 맡는다
  const written = form.values.body.trim() !== '';
  useLeaveConfirm(written, t('kasl.comment.leave.write'), {});
  useDraft(draft, written, t('kasl.comment.discard.reply'), bodyInput);
  const isBlocked = blocked !== undefined;
  const reply = parentId !== undefined;
  if (isBlocked && guestRefusal !== null) setGuestRefusal(null);
  const cannotWrite = t(reply ? 'kasl.comment.write.blocked.reply' : 'kasl.comment.write.blocked');
  const kept = (how: keyof typeof KEPT_KEYS) => t(KEPT_KEYS[how][reply ? 1 : 0]);
  useLayoutEffect(() => {
    if (written) onDraft?.({ policy, memberId });
    // 막힌 폼은 글을 모두 지워도(잘라내기) 그대로 둔다: 쓰던 칸이 초점과 함께 사라지지 않게
    else if (!isBlocked) onDraft?.(null);
  }, [written, isBlocked, policy, memberId, onDraft]);
  useLayoutEffect(
    () => () => {
      onDraft?.(null);
    },
    [onDraft],
  );
  const cancel =
    onCancel === undefined || draft === undefined
      ? onCancel
      : () => {
          draft.guard.confirm(onCancel, draft.place);
        };
  const finish = (receipt: CommentReceipt, sent: WrittenValues) => {
    personal.clear();
    confirmedBody.current = null;
    setVerified(false);
    setSubmission(null);
    form.reset();
    onWritten(receipt, sent);
  };
  const body = form.field('body');
  const failure = form.submitError;
  // 거절된 자리에서 다음에 할 일을 새 창의 링크와 함께 알린다
  const refusal =
    termsRefused && unagreed ? (
      <>
        <TermsLink
          classNames={classNames}
          message={t(reply ? 'kasl.comment.terms.refused.reply' : 'kasl.comment.terms.refused')}
          newWindow
        />{' '}
        {kept('terms')}
      </>
    ) : guestRefusal === 'audience' && !member ? (
      <>
        <LoginLink
          classNames={classNames}
          message={t('kasl.comment.write.membersOnly')}
          newWindow
        />{' '}
        {kept('guest')}
      </>
    ) : guestRefusal === 'closed' && !member ? (
      `${t('kasl.comment.policy.closed')} ${cannotWrite} ${kept('none')}`
    ) : null;
  const alerted = isBlocked || refusal !== null || failure !== null;
  const describedBy = [
    ...(verified ? [verifiedId] : []),
    ...(!member && personal.kinds !== null ? [warningId] : []),
  ];

  return (
    <>
      {concealed !== null && concealed.notice !== null && (
        <div {...CONCEALED_NOTICE}>{concealed.notice}</div>
      )}
      <form
        ref={formElement}
        noValidate
        {...concealedProps(concealed)}
        aria-labelledby={headingId}
        className={concealedProps(concealed).hidden ? undefined : classNames.form}
        onSubmit={(event) => {
          if (isBlocked) event.preventDefault();
          else form.handleSubmit(event);
        }}
        data-kasl-comment-form={parentId === undefined ? 'new' : 'reply'}
      >
        <h3 id={headingId} className={classNames.sectionTitle}>
          {heading}
        </h3>
        {statusRef !== undefined && (
          // 비어 있는 동안에는 자리(폼의 줄 간격)를 차지하지 않게 숨긴다. 초점은 글이 채워진 렌더 뒤에 온다
          <p
            ref={statusRef}
            tabIndex={-1}
            hidden={!status}
            className={status ? classNames.status : undefined}
          >
            {status ? <ToneIcon tone="success" /> : null}
            {status ?? ''}
          </p>
        )}
        {children}
        {verified && (
          <p id={verifiedId} className={classNames.notice}>
            <ToneIcon tone="info" />
            {t('kasl.comment.emailCode.afterFailure')}
          </p>
        )}
        <BodyField
          {...body}
          inputRef={(element) => {
            body.inputRef(element);
            bodyInput.current = element;
          }}
          label={t('kasl.comment.field.body')}
          max={policy.maxLength}
          classNames={classNames}
          focusOnMount={focusOnMount}
          onEscape={cancel}
          describedBy={describedBy}
        />
        <PersonalDataWarning
          check={personal}
          edit={false}
          classNames={classNames}
          {...(member ? {} : { id: warningId, focusTarget: bodyInput })}
        />
        <p
          role="alert"
          className={alerted ? classNames.alert : undefined}
          data-kasl-comment-blocked={isBlocked ? '' : undefined}
        >
          {alerted ? <ToneIcon tone="danger" /> : null}
          {isBlocked ? (
            <span>
              {blocked}
              {resume === undefined && ` ${cannotWrite}`}
              {written && ` ${kept(resume ?? 'none')}`}
            </span>
          ) : refusal !== null ? (
            <span>{refusal}</span>
          ) : failure === null ? (
            ''
          ) : (
            describeCommentFailure(failure, t, locale)
          )}
        </p>
        {!isBlocked && refusal === null && ((signedOut && written) || lost.shown) && (
          <SignedOutNotice
            key={lost.times}
            message={t(
              member
                ? 'kasl.comment.signedOut.login'
                : reply
                  ? 'kasl.comment.signedOut.choiceReply'
                  : 'kasl.comment.signedOut.choice',
            )}
            classNames={classNames}
          />
        )}
        <p className={classNames.actions}>
          <SubmitButton
            buttonRef={submitButton}
            opensDialog={!member}
            submitting={form.submitting || isBlocked}
            classNames={classNames}
          >
            {parentId === undefined ? t('kasl.comment.submit') : t('kasl.comment.submitReply')}
          </SubmitButton>
          {cancel !== undefined && (
            <button type="button" className={classNames.secondaryButton} onClick={cancel}>
              {t('kasl.comment.action.cancel')}
            </button>
          )}
        </p>
      </form>
      {!member && (
        <GuestDialog
          api={api}
          target={target}
          policy={policy}
          parentId={parentId}
          body={form.values.body}
          submission={submission}
          contact={guestContact}
          onContact={onGuestContact}
          classNames={classNames}
          onWritten={finish}
          onClose={() => {
            setSubmission(null);
            // 연 버튼으로 돌아간다. 대화상자도 되돌리지만, 마우스로 누른 버튼에 초점을 두지 않는 브라우저(Safari)는 되돌릴 곳을 모른다
            focusAfterRender(submitButton);
          }}
          onRefused={(refused) => {
            setSubmission(null);
            setGuestRefusal(refused);
            // 쓴 글이 남은 댓글 칸으로 옮긴다: 바로 다음이 까닭과 로그인 링크다
            focusAfterRender(bodyInput);
            void queryClient.invalidateQueries({ queryKey: [COMMENTS_URL] });
          }}
          onBodyRejected={(rejection) => {
            setSubmission(null);
            setVerified(rejection.verified);
            if (rejection.message !== null) form.showErrors({ body: rejection.message });
            else personal.warned(rejection.error);
          }}
        />
      )}
    </>
  );
}

export { BodyField };
