import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { hasProblemCode, isApiError, isRateLimited } from '../api/errors.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { Dialog, DialogDescription, DialogTitle } from '../headless/Dialog.tsx';
import { type FormErrors, useForm } from '../headless/form.ts';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useLocale } from '../i18n/react.tsx';
import { CheckRow, TextRow } from '../moderation/parts.tsx';
import { useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { type CodeClock, CodeStep } from '../site/code-step.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import type {
  CommentApi,
  CommentEmailCodeState,
  CommentPolicy,
  CommentReceipt,
  CommentTargetRef,
  GuestCreateRequest,
} from './api.ts';
import { useCommentT } from './messages/index.ts';
import {
  type CommentClassNames,
  PasswordField,
  SubmitButton,
  codeStepClassNames,
  describeCommentFailure,
  lengthOf,
  personalDataKinds,
} from './parts.tsx';

/** 개인정보 처리방침 화면의 주소(언어 접두어 제외, 코어의 `PRIVACY_POLICY_PATH`와 같다) */
const PRIVACY_PATH = '/privacy';

/** 이용약관 화면의 주소(언어 접두어 제외, 코어의 `TERMS_PATH`와 같다) */
const TERMS_PATH = '/terms';

/** 닉네임의 글자 수 한도. 서버의 검사와 같다 */
const NICKNAME_MAX = 20;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 비회원이 이 화면에서 마지막으로 적은 닉네임과 이메일. 다음에 여는 대화상자에 채워 둔다. 화면의 상태에만 두고 저장소에는 두지 않는다 */
export interface GuestContact {
  nickname: string;
  email: string;
}

/** 쓰기 폼이 보낸 값 가운데 화면에 다시 보일 것(비밀번호는 넣지 않는다) */
export interface WrittenValues {
  nickname: string;
  body: string;
  /** 이메일을 남겼는지(등록 안내 메일을 알린다). 주소는 넘기지 않는다 */
  emailGiven: boolean;
  /** 이 브라우저에서 조금 전에 인증한 주소라 인증 코드를 묻지 않고 등록했는지 */
  emailReused: boolean;
}

interface GuestValues {
  nickname: string;
  password: string;
  passwordConfirm: string;
  email: string;
  emailConsent: boolean;
  replyNotice: boolean;
  website: string;
}

const EMPTY: GuestValues = {
  nickname: '',
  password: '',
  passwordConfirm: '',
  email: '',
  emailConsent: false,
  replyNotice: false,
  website: '',
};

/** 비회원 이메일의 인증 코드를 기다리는 단계 */
interface CodeStage {
  /** 코드를 받는 동안 붙들어 둔 댓글. 인증하면 이것을 그대로 등록한다 */
  request: GuestCreateRequest;
  email: string;
  sentAt: number;
  /** 앞서 보낸 코드를 이어 쓰면 그 코드의 남은 시간. 방금 보냈으면 없다 */
  clock: CodeClock | undefined;
}

/** 작성 표가 맞지 않다는 오류인지. 코드 요청은 댓글을 감싸 보내므로 칸 이름에 `comment.`이 붙을 수 있다 */
const isTokenRejected = (error: unknown) =>
  isApiError(error, 'validation') &&
  error.fieldErrors.some((item) => item.field === 'token' || item.field === 'comment.token');

/** 서버의 칸 오류. 코드 요청의 칸 이름(`comment.nickname`)은 폼의 칸 이름(`nickname`)으로 바꾼다 */
function writeFieldErrors(error: unknown): FormErrors<GuestValues & { body: string }> | undefined {
  const fields = fieldErrorsFromApi<GuestValues & { body: string }>(error);
  if (fields === undefined) return undefined;
  return Object.fromEntries(
    Object.entries(fields).map(([name, message]) => [name.replace(/^comment\./, ''), message]),
  );
}

/** 비회원이 쓰는 사이 쓸 수 없게 된 까닭: 회원만 쓰는 글이 됨(`audience`), 관리자가 닫음(`closed`) */
export type GuestRefusal = 'audience' | 'closed';

function refusalOf(error: unknown): GuestRefusal | null {
  if (hasProblemCode(error, 'comment-audience')) return 'audience';
  return hasProblemCode(error, 'comments-closed') ? 'closed' : null;
}

/** 비회원의 대화상자를 여는 요청 하나. 열 때마다 새로 만든다 */
export interface GuestSubmission {
  /** 이 글이 개인정보로 보인다는 경고를 보고 그대로 보내기로 했는지 */
  personalDataConfirmed: boolean;
  /** 열면서 바로 보낼지: 경고의 [그대로 보내기]는 앞서 적은 값으로 이어서 보낸다 */
  send: boolean;
}

/** 댓글 내용 때문에 등록하지 못했다: 칸 오류의 글이거나(`message`), 개인정보 경고다(`message`가 없고 `error`가 그 답) */
export interface BodyRejection {
  error: unknown;
  message: string | null;
  /** 이메일 인증은 마쳤는지. 다시 등록해도 코드를 묻지 않는다 */
  verified: boolean;
}

/**
 * 비회원이 댓글·답글을 등록하는 대화상자. 닉네임·비밀번호(확인 칸과 함께)·선택 이메일과, 그 정보를 받는 안내가 여기에 있다.
 *
 * - 작성 표는 쓰기 폼이 나올 때 받는다(기한 없음, 서버가 작성에 걸린 시간을 잰다). 표가 맞지 않으면(400 `token`) 새 표를 받아 한 번 다시
 *   보낸다. 그래서 닫혀 있어도 그려 두고, 적은 값도 여기에 남는다.
 * - 이메일을 적은 비회원은 [등록]을 누르면 그 주소로 인증 코드를 받고, 코드를 넣어야 등록된다. 서버가 댓글을 먼저 검사한 뒤에만 코드를
 *   보내므로 칸 오류와 개인정보 경고는 코드보다 앞에 나온다. 코드는 같은 대화상자의 다음 단계이고, 앞 단계의 폼을 떼지 않고 가려 두어 적은
 *   값이 그대로 남는다. 이 브라우저에서 조금 전에 인증한 주소면 코드를 묻지 않는다.
 * - 댓글 내용의 문제는 여기서 고칠 수 없으므로 닫고 쓰기 폼에 알린다(`onBodyRejected`).
 * - 쓰는 사이 회원만 쓰는 글이 되었거나 관리자가 댓글을 닫았으면 여기서 할 수 있는 일이 없다: 닫고 쓰기 폼이 까닭을 보인다(`onRefused`).
 * - 보내는 동안에는 닫히지 않는다: 닫으면 취소한 것처럼 보이지만 보낸 요청은 끝까지 간다. 적던 값이 있으므로 바깥을 눌러도 닫히지 않는다.
 * - 코드 단계에서 닫아도 코드는 살아 있어, 다시 등록하면 그 코드를 이어 쓴다.
 * - 봇 함정 칸(`website`)은 보조기기에 읽히지 않게 감춘다.
 */
export function GuestDialog({
  api,
  target,
  policy,
  parentId,
  body,
  submission,
  contact,
  onContact,
  classNames,
  onWritten,
  onClose,
  onRefused,
  onBodyRejected,
}: {
  api: CommentApi;
  target: CommentTargetRef;
  policy: CommentPolicy;
  parentId: number | undefined;
  /** 등록할 글. 열려 있는 동안에는 바뀌지 않는다(배경은 조작할 수 없다) */
  body: string;
  /** 있으면 연다 */
  submission: GuestSubmission | null;
  contact: GuestContact | undefined;
  onContact: ((contact: GuestContact) => void) | undefined;
  classNames: CommentClassNames;
  onWritten: (receipt: CommentReceipt, sent: WrittenValues) => void;
  /** 등록하지 않고 닫았다 */
  onClose: () => void;
  /** 쓰는 사이 비회원이 쓸 수 없는 글이 되어 거절되었다 */
  onRefused: (refusal: GuestRefusal) => void;
  onBodyRejected: (rejection: BodyRejection) => void;
}) {
  const t = useCommentT();
  const locale = useLocale();
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const reply = parentId !== undefined;
  const [emailOpened, setEmailOpened] = useState(false);
  const token = useRef<string | null>(null);
  const [codeStage, setCodeStage] = useState<CodeStage | null>(null);
  // 코드 단계의 확인·다시 받기를 기다리는 중인지. 그동안 닫거나 앞 단계로 돌아가면 끝난 요청이 화면을 되돌린다
  const codeBusy = useRef(false);
  // 인증한 뒤의 등록이 실패했을 때: 그 실패(칸 오류로 따로 보이면 `error`가 없다)
  const [afterVerify, setAfterVerify] = useState<{ error: unknown; verified: boolean } | null>(
    null,
  );
  // 코드 메일의 횟수 제한에 걸렸는지: 이메일 없이 쓰는 길을 함께 알린다
  const [codeLimited, setCodeLimited] = useState(false);
  const afterVerifyRef = useRef<HTMLParagraphElement | null>(null);
  const formRef = useRef<HTMLFormElement>(null);

  useEffect(() => {
    let live = true;
    api
      .formToken(target, apiUrl)
      .then((issued) => {
        if (live) token.current = issued.token;
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, [api, apiUrl, target]);

  /** 비회원의 요청을 보낸다. 작성 표가 맞지 않으면 새 표를 받아 한 번 다시 보낸다 */
  const withToken = async <Result,>(
    request: GuestCreateRequest,
    call: (request: GuestCreateRequest) => Promise<Result>,
  ): Promise<Result> => {
    const current = { ...request, token: token.current ?? '' };
    try {
      return await call(current);
    } catch (error) {
      if (!isTokenRejected(error)) throw error;
      const issued = await api.formToken(target, apiUrl);
      token.current = issued.token;
      return call({ ...current, token: issued.token });
    }
  };
  const register = (request: GuestCreateRequest) =>
    withToken(request, (current) => api.createGuest(current, apiUrl));
  const requestCode = (request: GuestCreateRequest, resend: boolean) =>
    withToken(request, (current) => api.requestEmailCode(current, resend, apiUrl));
  const openCodeStage = (
    request: GuestCreateRequest,
    email: string,
    state: CommentEmailCodeState,
  ) => {
    setCodeStage({
      request,
      email,
      sentAt: Date.now(),
      clock:
        state.sent || state.expiresInSeconds === null || state.extensionsLeft === null
          ? undefined
          : { expiresInSeconds: state.expiresInSeconds, extensionsLeft: state.extensionsLeft },
    });
  };
  const askCode = async (request: GuestCreateRequest) => {
    try {
      return await requestCode(request, false);
    } catch (error) {
      if (isRateLimited(error)) setCodeLimited(true);
      throw error;
    }
  };

  /** 등록하고 결과를 돌려준다. 인증 코드를 기다려야 하면 코드 단계를 열고 `null`이다 */
  const send = async (values: GuestValues): Promise<CommentReceipt | null> => {
    const email = values.email.trim();
    const request: GuestCreateRequest = {
      type: target.type,
      id: target.id,
      nickname: values.nickname,
      password: values.password,
      body,
      token: token.current ?? '',
      website: values.website,
      personalDataConfirmed: submission?.personalDataConfirmed ?? false,
      ...(parentId === undefined ? {} : { parentId }),
      ...(email === '' ? {} : { email, emailConsent: values.emailConsent }),
      // 답글 알림은 원 댓글에만 있다(답글에는 답글이 달리지 않는다)
      ...(email === '' || reply ? {} : { replyNotice: values.replyNotice }),
    };
    if (email === '') return register(request);
    const first = await askCode(request);
    if (!first.verified) {
      openCodeStage(request, email, first);
      return null;
    }
    try {
      return await register(request);
    } catch (error) {
      // 인증한 지 30분이 그사이 지났다: 한 번만 코드 요청으로 돌아간다
      if (!hasProblemCode(error, 'comment-email-unverified')) throw error;
      const again = await askCode(request);
      if (again.verified) throw error;
      openCodeStage(request, email, again);
      return null;
    }
  };

  const form = useForm<GuestValues>({
    initialValues: EMPTY,
    validate: (values) => {
      const errors: { -readonly [Name in keyof GuestValues]?: string } = {};
      const nickname = lengthOf(values.nickname.trim());
      // 오류는 도움말을 되풀이하지 않고 무엇을 고칠지 알린다(빈 칸과 길이를 가른다)
      if (nickname === 0) {
        errors.nickname = t('kasl.comment.error.nicknameRequired');
      } else if (nickname < 2 || nickname > NICKNAME_MAX) {
        errors.nickname = t('kasl.comment.error.nicknameLength', { length: nickname });
      }
      // 회원 비밀번호와 같은 길이. 값은 서버가 규칙과 함께 준다
      const password = lengthOf(values.password);
      if (password < policy.guestPasswordMinLength || password > policy.guestPasswordMaxLength) {
        errors.password = t('kasl.comment.error.passwordLength', {
          min: policy.guestPasswordMinLength,
          max: policy.guestPasswordMaxLength,
          length: password,
        });
      }
      // 확인 칸은 화면에서만 비교한다. 서버로는 비밀번호 하나만 보낸다
      if (values.passwordConfirm === '') {
        errors.passwordConfirm = t('kasl.comment.error.passwordConfirm.required');
      } else if (values.passwordConfirm !== values.password) {
        errors.passwordConfirm = t('kasl.comment.error.passwordConfirm.mismatch');
      }
      const email = values.email.trim();
      if (email !== '' && !EMAIL.test(email)) errors.email = t('kasl.report.error.emailFormat');
      // 답글 알림 체크를 이메일이 빌 때 잠그지 않는다: 왜 안 되는지를 보낼 때 이메일 칸 옆 글로 알린다
      if (email === '' && values.replyNotice) {
        errors.email = t('kasl.comment.error.replyNoticeEmail');
      }
      if (email !== '' && !values.emailConsent) {
        errors.emailConsent = t('kasl.report.email.consentRequired');
      }
      return errors;
    },
    onSubmit: async (values) => {
      setAfterVerify(null);
      setCodeLimited(false);
      try {
        const receipt = await send(values);
        // 코드 단계로 넘어갔다: 아직 등록하지 않았으므로 적은 값을 그대로 둔다
        if (receipt === null) return {};
        const emailGiven = values.email.trim() !== '';
        finish(receipt, { emailGiven, emailReused: emailGiven });
        return undefined;
      } catch (error) {
        const fields = placeFailure(error, false);
        if (fields === undefined) throw error;
        return fields;
      }
    },
  });
  const remember = () => {
    onContact?.({ nickname: form.values.nickname, email: form.values.email });
  };
  const finish = (
    receipt: CommentReceipt,
    email: { emailGiven: boolean; emailReused: boolean },
  ) => {
    const { nickname } = form.values;
    remember();
    setCodeStage(null);
    setAfterVerify(null);
    // 닉네임과 이메일은 다음 댓글에 채워 둔다. 동의는 댓글마다 새로 받는다
    form.reset({ ...EMPTY, nickname, email: form.values.email });
    onWritten(receipt, { nickname, body, ...email });
  };
  /** 쓰는 사이 비회원이 쓸 수 없는 글이 되어 거절되었으면 쓰기 폼에 넘기고 `true`다(대화상자가 닫힌다) */
  const passRefusal = (error: unknown): boolean => {
    const refusal = refusalOf(error);
    if (refusal === null) return false;
    remember();
    onRefused(refusal);
    return true;
  };
  /**
   * 실패를 보일 자리를 정한다. 댓글 내용의 문제나 비회원이 쓸 수 없는 글이 된 것이면 쓰기 폼에 넘긴다(대화상자가 닫힌다). 이 폼의 칸 오류를 돌려주고, 칸 오류도 내용의
   * 문제도 아니면 `undefined`다
   */
  const placeFailure = (error: unknown, verified: boolean): FormErrors<GuestValues> | undefined => {
    if (personalDataKinds(error) !== null) {
      remember();
      onBodyRejected({ error, message: null, verified });
      return {};
    }
    if (passRefusal(error)) {
      return {};
    }
    const fields = writeFieldErrors(error);
    if (fields === undefined) return undefined;
    const { body: message, ...own } = fields;
    if (message !== undefined) {
      remember();
      onBodyRejected({ error, message, verified });
    }
    return own;
  };
  /** 인증을 마친 댓글을 등록한다. 실패하면 앞 단계로 돌아가 까닭을 보인다: 다시 [등록]해도 코드를 묻지 않는다 */
  const registerVerified = async (request: GuestCreateRequest) => {
    try {
      finish(await register(request), { emailGiven: true, emailReused: false });
    } catch (error) {
      // 그사이 세션이 바뀌어 인증을 다시 해야 하면 "인증은 마쳤다"고 하지 않는다
      const verified = !hasProblemCode(error, 'comment-email-unverified');
      const fields = placeFailure(error, verified);
      setCodeStage(null);
      setAfterVerify({ error: fields === undefined ? error : null, verified });
      if (fields !== undefined) form.showErrors(fields);
    }
  };
  /** 코드 단계의 요청이 끝날 때까지 닫기와 [이전 단계로 돌아가기]를 막는다 */
  const whileCodeBusy = async (work: () => Promise<void>) => {
    codeBusy.current = true;
    try {
      await work();
    } finally {
      codeBusy.current = false;
    }
  };

  // 열릴 때: 이 화면의 다른 폼에서 적은 닉네임과 이메일을 채운다
  const [shown, setShown] = useState<GuestSubmission | null>(null);
  if (submission !== shown) {
    setShown(submission);
    if (submission !== null && contact !== undefined) {
      if (contact.nickname !== form.values.nickname) form.setValue('nickname', contact.nickname);
      if (contact.email !== form.values.email) {
        form.setValue('email', contact.email);
        // 동의는 그때 적은 주소에 한 것이다
        form.setValue('emailConsent', false);
        form.setValue('replyNotice', false);
      }
    }
  }
  useEffect(() => {
    if (submission?.send === true) formRef.current?.requestSubmit();
  }, [submission]);

  useLayoutEffect(() => {
    // 옮겨 갈 칸이 없는 실패면 안내로 초점을 옮긴다(칸 오류는 폼이 옮긴다)
    if (afterVerify !== null && afterVerify.error !== null && afterVerifyRef.current !== null) {
      focusByCode(afterVerifyRef.current);
    }
  }, [afterVerify]);
  const inCodeStage = codeStage !== null;
  useLayoutEffect(() => {
    // 코드 단계는 맨 위부터 보인다: 아래의 [등록]까지 내려온 스크롤이 남으면 대화상자의 제목이 가려진 채 시작한다
    const panel = formRef.current?.closest('[role="dialog"]');
    if (inCodeStage && panel) panel.scrollTop = 0;
  }, [inCodeStage]);
  const nickname = form.field('nickname');
  const password = form.field('password');
  const passwordConfirm = form.field('passwordConfirm');
  const email = form.field('email');
  const consent = form.field('emailConsent');
  const replyNotice = form.field('replyNotice');
  // 이메일(선택)과 그 동의는 [이메일로 연락받기]를 눌러야 나온다. 동의는 이메일을 적을 때만 필요하고 고지 문구는 동의 칸과 함께
  // 나오므로 동의하는 순간에는 늘 보인다. 한 번 펼치면 다시 접지 않는다(적은 값이 숨은 채 보내지지 않게). 값이나 오류가 있으면
  // 처음부터 펼친다
  const emailOpen =
    emailOpened ||
    email.value !== '' ||
    consent.value ||
    replyNotice.value ||
    email.error !== undefined ||
    consent.error !== undefined;
  const failure = form.submitError ?? afterVerify?.error ?? null;
  const verifiedNote = afterVerify?.verified === true;
  const emailInput = useRef<HTMLElement | null>(null);
  const focusEmail = useRef(false);
  useLayoutEffect(() => {
    // [이메일로 연락받기]와 코드 단계의 [이전 단계로 돌아가기]는 누르면 사라지므로 초점을 나타난 이메일 칸으로 옮긴다
    if (focusEmail.current && emailInput.current !== null) {
      focusEmail.current = false;
      focusByCode(emailInput.current);
    }
  }, [emailOpened, codeStage]);

  const close = () => {
    if (form.submitting || codeBusy.current) return;
    remember();
    setCodeStage(null);
    onClose();
  };

  return (
    <Dialog
      open={submission !== null}
      onClose={close}
      closeOnBackdrop={false}
      {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
      {...(classNames.dialogBackdrop === undefined
        ? {}
        : { backdropClassName: classNames.dialogBackdrop })}
    >
      <DialogTitle className={classNames.dialogTitle}>
        {reply ? t('kasl.comment.guest.titleReply') : t('kasl.comment.guest.title')}
      </DialogTitle>
      <form
        ref={formRef}
        noValidate
        hidden={codeStage !== null}
        className={codeStage === null ? classNames.form : undefined}
        onSubmit={form.handleSubmit}
        data-kasl-comment-guest=""
      >
        {codeStage === null && (
          <DialogDescription className={classNames.help}>
            {reply ? t('kasl.comment.guest.leadReply') : t('kasl.comment.guest.lead')}
          </DialogDescription>
        )}
        <TextRow
          {...nickname}
          label={t('kasl.comment.field.nickname')}
          help={t('kasl.comment.field.nickname.help')}
          autoComplete="nickname"
          maxLength={NICKNAME_MAX}
          classNames={classNames}
        />
        <PasswordField
          {...password}
          label={t('kasl.comment.field.password')}
          help={t('kasl.comment.field.password.help', {
            min: policy.guestPasswordMinLength,
            max: policy.guestPasswordMaxLength,
          })}
          autoComplete="new-password"
          classNames={classNames}
        />
        <PasswordField
          {...passwordConfirm}
          label={t('kasl.comment.field.passwordConfirm')}
          help={t('kasl.comment.field.passwordConfirm.help')}
          autoComplete="new-password"
          classNames={classNames}
        />
        {!emailOpen && (
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={() => {
                focusEmail.current = true;
                setEmailOpened(true);
              }}
            >
              {t('kasl.comment.email.open')}
            </button>
          </p>
        )}
        <div hidden={!emailOpen} className={emailOpen ? 'contents' : undefined}>
          <TextRow
            {...email}
            inputRef={(element) => {
              email.inputRef(element);
              emailInput.current = element;
            }}
            type="email"
            required={false}
            label={t('kasl.comment.field.email')}
            help={t('kasl.comment.field.email.help')}
            autoComplete="email"
            maxLength={254}
            classNames={classNames}
          />
          <CheckRow
            {...consent}
            label={t('kasl.comment.field.emailConsent')}
            help={t('kasl.comment.field.emailConsent.help')}
            classNames={classNames}
          />
          {!reply && (
            <CheckRow
              {...replyNotice}
              label={t('kasl.comment.field.replyNotice')}
              help={t('kasl.comment.field.replyNotice.help')}
              classNames={classNames}
            />
          )}
        </div>
        {/* 봇 함정: 사람에게는 보이지 않고 보조기기에도 읽히지 않는다 */}
        <div
          aria-hidden="true"
          style={{
            position: 'absolute',
            left: '-10000px',
            width: 1,
            height: 1,
            overflow: 'hidden',
          }}
        >
          <label>
            website
            <input
              type="text"
              name="website"
              tabIndex={-1}
              autoComplete="off"
              value={form.values.website}
              onChange={(event) => {
                form.setValue('website', event.target.value);
              }}
            />
          </label>
        </div>
        {/* 안내와 실패를 한 묶음으로 둔다: 비어 있는 실패 자리까지 폼의 줄 간격을 차지해 아래의 [등록]이 화면 밖으로 밀리지 않게 */}
        <div className="flex flex-col gap-2">
          {/* 동의를 받는 칸이 아니라 안내다. 적던 값이 사라지지 않게 새 창으로 연다 */}
          <p className={classNames.help} data-kasl-comment-guest-terms="">
            {t('kasl.comment.guestTerms')}{' '}
            <NewWindowLink href={to(TERMS_PATH)} className={classNames.link}>
              {t('kasl.comment.guestTermsLink')}
            </NewWindowLink>
          </p>
          <p className={classNames.help} data-kasl-comment-privacy="">
            {t('kasl.comment.privacy', { days: policy.ipHashDays })}{' '}
            <NewWindowLink href={to(PRIVACY_PATH)} className={classNames.link}>
              {t('kasl.comment.privacyLink')}
            </NewWindowLink>
          </p>
          {verifiedNote && (
            <p ref={afterVerifyRef} tabIndex={-1} className={classNames.notice}>
              <ToneIcon tone="info" />
              {t('kasl.comment.emailCode.afterFailure')}
            </p>
          )}
          <p
            ref={verifiedNote ? undefined : afterVerifyRef}
            tabIndex={-1}
            role="alert"
            className={failure === null ? undefined : classNames.alert}
          >
            {failure !== null ? <ToneIcon tone="danger" /> : null}
            {failure === null ? '' : describeCommentFailure(failure, t, locale)}
            {failure !== null && codeLimited ? ` ${t('kasl.comment.emailCode.withoutEmail')}` : ''}
          </p>
        </div>
        {/* [취소]가 먼저, 확인([등록])이 끝: 확인 대화상자와 같은 차례 */}
        <p className={classNames.dialogActions ?? classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            aria-disabled={form.submitting ? true : undefined}
            onClick={close}
          >
            {t('kasl.comment.action.cancel')}
          </button>{' '}
          <SubmitButton submitting={form.submitting} classNames={classNames}>
            {t('kasl.comment.guest.submit')}
          </SubmitButton>
        </p>
      </form>
      {codeStage !== null && (
        <>
          <CodeStep
            email={codeStage.email}
            sentAt={codeStage.sentAt}
            initialClock={codeStage.clock}
            classNames={codeStepClassNames(classNames)}
            heading={t('kasl.comment.emailCode.title')}
            headingLevel={3}
            submitLabel={t('kasl.comment.emailCode.submit')}
            note={
              codeStage.clock === undefined
                ? t('kasl.comment.emailCode.note')
                : `${t('kasl.comment.emailCode.reused')} ${t('kasl.comment.emailCode.note')}`
            }
            changeEmailLabel={t('kasl.comment.emailCode.back')}
            describeFailure={(error) => describeCommentFailure(error, t, locale)}
            onVerify={(code) =>
              whileCodeBusy(async () => {
                await api.verifyEmailCode(code);
                await registerVerified(codeStage.request);
              })
            }
            onExtend={() => api.extendEmailCode()}
            onResend={() =>
              whileCodeBusy(async () => {
                let state: CommentEmailCodeState;
                try {
                  state = await requestCode(codeStage.request, true);
                } catch (error) {
                  if (!passRefusal(error)) throw error;
                  setCodeStage(null);
                  return;
                }
                // 코드 확인의 답을 받지 못했지만 서버에서는 인증된 경우: 새 코드가 필요 없다
                if (state.verified) await registerVerified(codeStage.request);
                else openCodeStage(codeStage.request, codeStage.email, state);
              })
            }
            onChangeEmail={() => {
              if (codeBusy.current) return;
              focusEmail.current = true;
              setCodeStage(null);
            }}
          />
        </>
      )}
    </Dialog>
  );
}
