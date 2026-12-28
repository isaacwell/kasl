import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import type { AdminLinkKind, SetupRegisterResponse } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useKaslT } from '../../i18n/react.tsx';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { AdminForm, TextField, useFormGuard } from '../AdminForm.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { EMAIL_PATTERN } from '../email-format.ts';
import { ErrorIcon } from '../icons.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { LOGIN_PATH, useAuth } from './AuthProvider.tsx';
import { DEVICE_ENDPOINTS, type LinkEndpoints, SETUP_ENDPOINTS } from './auth-api.ts';
import { describeAuthError } from './errors.ts';
import {
  captureLinkToken,
  clearLinkToken,
  forgetLinkOpened,
  leaveReopenNotice,
  useLinkTokenGeneration,
  wasLinkOpened,
} from './link-token.ts';
import { CodesSavedGate, RecoveryCodeList } from './RecoveryCodeList.tsx';
import { isWebAuthnSupported } from './webauthn.ts';

/** 패스키 이름의 최대 길이. 서버의 검증과 같다 */
const NAME_MAX = 50;

export interface SetupPageProps {
  /** 링크를 확인하고 등록하는 주소. 기본은 초대·재설정 링크(`/api/admin/setup/*`) */
  endpoints?: LinkEndpoints;
}

/** 링크의 종류별 안내 문구. 그 밖의 종류는 초대와 같은 문구를 쓴다 */
const GUIDE = {
  INVITE: 'kasl.setup.guide.invite',
  RESET: 'kasl.setup.guide.reset',
  ADD_DEVICE: 'kasl.setup.guide.device',
} as const satisfies Partial<Record<AdminLinkKind, string>>;

/** 기기 추가 링크로 새 기기의 패스키를 등록하는 화면 (`<관리자 주소>/device#<토큰>`). */
export function DevicePage() {
  return <SetupPage endpoints={DEVICE_ENDPOINTS} />;
}

/**
 * 링크로 설정 (`<관리자 주소>/setup#<토큰>`).
 *
 * 1. 주소의 fragment에서 토큰을 읽고 **주소에서 지운다.** 토큰은 메모리에만 두고 요청 본문으로만 보낸다.
 *    그래서 화면을 새로 고치면 토큰이 없다. 이메일의 링크로 연 적이 있으면 링크를 다시 누르라고 안내한다(링크는 아직 쓸 수 있다).
 * 2. 링크를 확인해 어느 계정인지 보인다. 쓸 수 없는 링크(만료, 사용됨, 취소됨)는 사유를 구분하지 않고 안내한다.
 * 3. 패스키 이름을 받아 등록한다. 계정에 이메일이 없으면(첫 관리자) 주소를 함께 받는다.
 * 4. 완료: ① 복구 코드를 **한 번만** 보이고 ② 확인 이메일 ③ 다음에 할 일(두 번째 패스키, 첫 설정이면 관리자 초대)을 안내한다.
 *    로그인은 되지 않으므로 로그인 화면으로 보낸다. 복구 코드가 있으면 "보관했습니다"에 체크해야 넘어간다.
 */
export function SetupPage({ endpoints = SETUP_ENDPOINTS }: SetupPageProps) {
  // 열려 있는 화면에 다른 링크가 들어오면(주소의 `#` 뒤만 바뀐다) 그 링크로 처음부터 다시 한다
  const generation = useLinkTokenGeneration();
  return <Setup key={generation} endpoints={endpoints} generation={generation} />;
}

function Setup({ endpoints, generation }: Required<SetupPageProps> & { generation: number }) {
  const t = useKaslAdminT();
  const common = useKaslT();
  const { authApi } = useAuth();
  const [token] = useState(captureLinkToken);
  // 다른 기기를 더하는 링크는 이메일이 아니라 다른 기기의 화면에서 옮겨 온 링크라 "이메일의 링크를 다시"라고 하지 않는다
  // 표시는 주소창의 경로로 적혀 있다. 라우터의 `useLocation()`은 관리자 주소를 뗀 경로라 맞지 않는다
  const [reopen] = useState(
    () => endpoints !== DEVICE_ENDPOINTS && wasLinkOpened(window.location.pathname),
  );
  useEffect(() => leaveReopenNotice, []);
  const [supported] = useState(isWebAuthnSupported);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [errors, setErrors] = useState<{
    name?: string | undefined;
    email?: string | undefined;
  }>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [gone, setGone] = useState(false);
  const [done, setDone] = useState<SetupRegisterResponse | null>(null);
  const nameRef = useRef<HTMLInputElement>(null);
  const emailRef = useRef<HTMLInputElement>(null);
  const doneRef = useRef<HTMLHeadingElement>(null);
  const guard = useFormGuard();
  const device = endpoints === DEVICE_ENDPOINTS;

  const link = useQuery({
    // 토큰은 키에 넣지 않는다(캐시 키는 개발 도구에 보인다). 몇 번째로 읽은 링크인지만 넣는다
    queryKey: ['kasl', 'admin', 'link', endpoints.options, generation],
    queryFn: () => authApi.linkOptions(endpoints, token ?? ''),
    enabled: token !== null,
    retry: false,
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
  });

  // 쓸 수 없는 링크다: 새로 고쳐도 다시 열라고 안내하지 않는다
  const unusable = isApiError(link.error, 'not-found');
  useEffect(() => {
    if (unusable) forgetLinkOpened();
  }, [unusable]);

  // 결과를 그리는 커밋 안에서 초점을 옮긴다(useLayoutEffect). useEffect는 화면이 보인 뒤에 돌 수 있어, 그 사이에 사용자가
  // 누른 버튼의 초점 이동(예: CodesSavedGate가 체크 칸으로 옮긴 초점)을 늦게 도는 effect가 제목으로 되돌려 버린다
  useLayoutEffect(() => {
    if (done !== null && doneRef.current !== null) focusByCode(doneRef.current);
  }, [done]);

  // 첫 관리자의 첫 설정: 계정에 이메일이 없는 링크(서버 명령 issue-reset-link로 만든 첫 관리자의 링크)다.
  // 초대·재설정과 문구를 나눈다(재설정의 "이전 패스키는 이미 쓸 수 없다"는 첫 설정에 맞지 않는다)
  const first = !device && link.data?.emailRequired === true;
  const heading = (
    <PageHeading className="text-2xl font-bold">
      {t(first ? 'kasl.setup.first.title' : 'kasl.setup.title')}
    </PageHeading>
  );

  if (done !== null) {
    const codes = done.recoveryCodes;
    return (
      <>
        {heading}
        <h2 ref={doneRef} tabIndex={-1} className="text-xl font-bold">
          {t('kasl.setup.done.title')}
        </h2>
        <p>
          {t(
            device
              ? 'kasl.setup.done.deviceBody'
              : first
                ? 'kasl.setup.done.firstBody'
                : 'kasl.setup.done.body',
          )}
        </p>
        {codes.length > 0 && <RecoveryCodeList codes={codes} />}
        {done.emailVerificationSent && (
          <Notice tone="info">{t('kasl.setup.done.emailSent')}</Notice>
        )}
        {!device && <NextSteps first={first} />}
        {codes.length > 0 ? (
          <CodesSavedGate to={LOGIN_PATH} label={t('kasl.session.login')} />
        ) : (
          <div className="print:hidden">
            <LinkButton to={LOGIN_PATH} variant="primary">
              {t('kasl.session.login')}
            </LinkButton>
          </div>
        )}
      </>
    );
  }

  if (token === null && reopen) {
    return (
      <>
        {heading}
        <div data-kasl-link-reopen="">
          <Notice tone="info">{common('kasl.link.reopen')}</Notice>
        </div>
        <div>
          <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
        </div>
      </>
    );
  }
  if (token === null || gone || unusable) {
    return (
      <>
        {heading}
        <Notice tone="danger" title={t('kasl.setup.invalid.title')}>
          {t(device ? 'kasl.setup.invalid.deviceBody' : 'kasl.setup.invalid.body')}
        </Notice>
        <div>
          <LinkButton to={LOGIN_PATH}>{t('kasl.session.login')}</LinkButton>
        </div>
      </>
    );
  }
  if (link.isPending) return <LoadingState label={t('kasl.setup.checking')} />;
  if (link.isError) {
    return (
      <>
        {heading}
        <ErrorState
          title={t('kasl.setup.failed.title')}
          description={describeAuthError(link.error, t)}
          onRetry={() => {
            void link.refetch();
          }}
        />
      </>
    );
  }

  const { account, emailRequired, kind } = link.data;
  const guide = first
    ? 'kasl.setup.guide.first'
    : kind in GUIDE
      ? GUIDE[kind as keyof typeof GUIDE]
      : GUIDE.INVITE;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (pending) return;
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();
    const next: { name?: string; email?: string } = {};
    if (trimmedName === '') next.name = t('kasl.passkey.name.required');
    else if (trimmedName.length > NAME_MAX) next.name = t('kasl.passkey.name.tooLong');
    // 형식이 틀린 주소는 패스키를 만들기 전에 막는다: 서버가 거부하면 방금 만든 패스키가 기기에만 남는다
    if (emailRequired && trimmedEmail === '') next.email = t('kasl.setup.email.required');
    else if (emailRequired && !EMAIL_PATTERN.test(trimmedEmail)) {
      next.email = t('kasl.setup.email.format');
    }
    setErrors(next);
    setFailure(null);
    if (next.name !== undefined) {
      if (nameRef.current !== null) focusByCode(nameRef.current);
      return;
    }
    if (next.email !== undefined) {
      if (emailRef.current !== null) focusByCode(emailRef.current);
      return;
    }
    setPending(true);
    authApi
      .linkRegister(endpoints, {
        token,
        name: trimmedName,
        ...(emailRequired ? { email: trimmedEmail } : {}),
      })
      .then(
        (response) => {
          guard.saved();
          clearLinkToken();
          setPending(false);
          setDone(response);
        },
        (cause: unknown) => {
          setPending(false);
          if (isApiError(cause, 'not-found')) {
            clearLinkToken();
            setGone(true);
            return;
          }
          const fieldErrors = fieldErrorsFromApi<{ name: string; email: string }>(cause);
          if (fieldErrors !== undefined && (fieldErrors.name ?? fieldErrors.email) !== undefined) {
            setErrors(fieldErrors);
            return;
          }
          setFailure(describeAuthError(cause, t));
        },
      );
  };

  return (
    <>
      {heading}
      {!supported && <Notice tone="warning">{t('kasl.passkey.error.unsupported')}</Notice>}
      <AccountSummary account={account} />
      <p>{t(guide)}</p>
      {!device && <PasskeyGuide />}
      {/* 기기 이름 하나만 받는 링크에서는 묻지 않는다: 다시 적으면 된다 */}
      <AdminForm {...(emailRequired ? { guardLeave: guard } : {})} onSubmit={submit}>
        <TextField
          label={t('kasl.passkey.name.label')}
          help={t('kasl.passkey.name.help')}
          required
          autoComplete="off"
          maxLength={NAME_MAX}
          value={name}
          error={errors.name}
          inputRef={nameRef}
          onChange={(value) => {
            setName(value);
            setErrors((current) => ({ ...current, name: undefined }));
          }}
        />
        {emailRequired && (
          <TextField
            label={t('kasl.account.email')}
            help={t('kasl.setup.email.help')}
            moreHelp={t('kasl.setup.email.help.more')}
            required
            type="email"
            autoComplete="email"
            value={email}
            error={errors.email}
            inputRef={emailRef}
            onChange={(value) => {
              setEmail(value);
              setErrors((current) => ({ ...current, email: undefined }));
            }}
          />
        )}
        <div className="flex flex-col items-start gap-3">
          <Button type="submit" variant="primary" aria-disabled={pending ? true : undefined}>
            {t('kasl.setup.action')}
          </Button>
          <p role="status">{pending ? t('kasl.setup.pending') : ''}</p>
          {failure !== null && (
            <p role="alert" className="text-danger flex items-start gap-1 font-medium">
              <ErrorIcon className="mt-0.5 size-5 shrink-0" />
              {failure}
            </p>
          )}
        </div>
      </AdminForm>
    </>
  );
}

/**
 * 등록할 계정. 표시 이름과 아이디가 같으면 한 줄, 다르면 두 줄로 보인다. 설정·복구 등록 화면이 함께 쓴다.
 */
export function AccountSummary({
  account,
}: {
  account: { displayName: string; username: string };
}) {
  const t = useKaslAdminT();
  const rows =
    account.displayName === account.username
      ? [{ label: t('kasl.setup.account'), value: account.username }]
      : [
          { label: t('kasl.setup.account.displayName'), value: account.displayName },
          { label: t('kasl.account.username'), value: account.username },
        ];
  return (
    <dl className="border-line-strong rounded-card flex flex-col gap-2 border p-4">
      {rows.map((row) => (
        <div key={row.label} className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-28 shrink-0">{row.label}</dt>
          <dd>{row.value}</dd>
        </div>
      ))}
    </dl>
  );
}

/**
 * 패스키가 무엇인지, 어디에 저장하면 좋은지, 휴대폰에 저장할 때 무엇이 필요한지.
 * 첫 설정·초대·재설정·복구 등록 화면이 같은 문구를 쓴다. 보안 키의 설명은 이 화면에서 처음 나오는 곳(첫 문단)에만 붙인다.
 */
export function PasskeyGuide() {
  const t = useKaslAdminT();
  return (
    <>
      <p>{t('kasl.passkey.about')}</p>
      <p>{t('kasl.passkey.preferPhone')}</p>
      <p>
        {t('kasl.setup.where')} {t('kasl.passkey.bluetooth')}
      </p>
    </>
  );
}

/** 등록을 마친 뒤 할 일: 두 번째 패스키, 첫 설정이면 다른 관리자 초대 */
export function NextSteps({ first = false }: { first?: boolean }) {
  const t = useKaslAdminT();
  return (
    <section className="flex flex-col gap-2">
      <h3 className="text-lg font-bold">{t('kasl.setup.next.title')}</h3>
      <ul className="flex list-disc flex-col gap-1 ps-5">
        <li>{t('kasl.setup.next.second')}</li>
        {first && <li>{t('kasl.setup.next.invite')}</li>}
        {first && <li>{t('kasl.setup.next.launch')}</li>}
      </ul>
    </section>
  );
}
