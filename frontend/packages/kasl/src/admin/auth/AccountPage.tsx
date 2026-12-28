import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useFailureActions, useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import { isApiError, isReauthRequired, isSessionEnded } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { AdminPasskey, DeviceLink } from '../../api/types.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useRemovedRowFocus,
} from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { useNotify } from '../Notice.tsx';
import { AdminTabs, ErrorState, LoadingState, PageHeader, WhenSettled } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { useTabParam } from '../tab-param.ts';
import { ThemeSelect } from '../ThemeSelect.tsx';
import {
  DeviceLinkSection,
  EmailSection,
  LoginHistorySection,
  RecoveryCodesSection,
  type RunAction,
  Section,
} from './AccountSections.tsx';
import { useAuth, useMe } from './AuthProvider.tsx';
import { PASSKEYS_URL, RECOVERY_CODES_URL } from './auth-api.ts';
import { describeAuthError } from './errors.ts';
import { ACCOUNT_TAB, AccountTabReminders } from './pages.tsx';
import { RecoveryCodeList } from './RecoveryCodeList.tsx';

/** 계정당 패스키 최대 개수. 서버가 강제하고 화면은 추가 버튼을 감출 때만 쓴다 */
const MAX_PASSKEYS = 10;
const NAME_MAX = 50;

type PasskeyAction = 'rename' | 'delete' | 'suspend' | 'resume';
type DialogState =
  | { kind: 'add' }
  | { kind: Exclude<PasskeyAction, 'resume'>; passkey: AdminPasskey }
  | { kind: 'sessions' }
  | null;

interface NameDialogProps {
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  initialName: string;
  onConfirm: (name: string) => void;
  onCancel: () => void;
}

/** 패스키 이름을 받는 대화상자(추가, 이름 변경). 열릴 때마다 새로 그려 입력을 처음 값으로 둔다 */
function NameDialog({
  open,
  title,
  description,
  confirmLabel,
  initialName,
  onConfirm,
  onCancel,
}: NameDialogProps) {
  const t = useKaslAdminT();
  const [name, setName] = useState(initialName);
  const [error, setError] = useState<string | undefined>(undefined);
  const inputRef = useRef<HTMLInputElement>(null);
  const formId = useId();
  useUnsavedInput(open && name !== initialName);
  const guard = useCloseGuard(false, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    const trimmed = name.trim();
    if (trimmed === '' || trimmed.length > NAME_MAX) {
      setError(trimmed === '' ? t('kasl.passkey.name.required') : t('kasl.passkey.name.tooLong'));
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    onConfirm(trimmed);
  };

  return (
    <AdminDialog
      open={open}
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={description}
      initialFocus={inputRef}
      footer={
        <>
          <Button onClick={guard.close}>{t('kasl.confirm.cancel')}</Button>
          <Button type="submit" form={formId} variant="primary">
            {confirmLabel}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit}>
        <TextField
          label={t('kasl.passkey.name.label')}
          help={t('kasl.passkey.name.help')}
          required
          autoComplete="off"
          maxLength={NAME_MAX}
          value={name}
          error={error}
          inputRef={inputRef}
          onChange={(value) => {
            setName(value);
            setError(undefined);
          }}
        />
      </form>
    </AdminDialog>
  );
}

/**
 * 내 계정 (`/api/admin/me/**`).
 *
 * 탭 셋으로 나눈다(`?tab=`). 내 정보: 이름·역할, 이메일 변경, 화면 모드. 로그인 수단: 패스키 관리(추가·이름 변경·일시 중지·해제·
 * 삭제), 다른 기기 추가(링크와 QR 코드), 복구 코드 재발급. 로그인 기록: 내 로그인 기록, 다른 세션 모두 로그아웃.
 * 변경은 모두 재인증이 필요하다. 서버가 403 `reauth-required`를 주면 API 클라이언트가 재인증 창을 띄우고 같은 요청을 다시 보낸다.
 * 복구에서 시작된 세션이면 24시간 동안 막힌 동작의 버튼을 그리지 않고 그 자리에 이유를 적는다.
 */
export function AccountPage() {
  return (
    <LeaveGuardScope>
      <Account />
    </LeaveGuardScope>
  );
}

function Account() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const tabParam = useTabParam();
  const tabsRef = useRef<HTMLDivElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const { authApi, refresh, signedOut } = useAuth();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const failures = useFailureActions();
  const queryClient = useQueryClient();
  const [dialog, setDialog] = useState<DialogState>(null);
  const [busy, setBusy] = useState(false);
  /** 상태 줄이 없는 동작(기기 연결, 복구 코드)이 도는 중인지 */
  const [working, setWorking] = useState(false);
  const passkeyStatus = useActionStatus();
  const sessionsStatus = useActionStatus();
  const [deviceLink, setDeviceLink] = useState<DeviceLink | null>(null);
  /** 방금 재발급한 복구 코드. 메모리에만 두고, 화면을 닫으면 버린다 */
  const [newCodes, setNewCodes] = useState<readonly string[] | null>(null);
  const codesHeadingRef = useRef<HTMLHeadingElement>(null);
  // 패스키를 지우거나 개수 한도를 채우면 누른 버튼이 사라진다. 패스키 구역의 제목으로 옮긴다
  const [passkeysHeadingRef, focusPasskeys] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  // 새 복구 코드를 다 보고 [완료]를 누르면 복구 코드 구역의 제목으로 돌아간다
  const [codesSectionRef, focusCodesSection] = useRemovedRowFocus<HTMLHeadingElement>();

  // 결과를 그리는 커밋 안에서 초점을 옮긴다(useLayoutEffect). useEffect는 화면이 보인 뒤에 돌 수 있어, 그 사이에 사용자가
  // 옮긴 초점을 늦게 도는 effect가 제목으로 되돌려 버린다
  useLayoutEffect(() => {
    if (newCodes !== null && codesHeadingRef.current !== null) {
      focusByCode(codesHeadingRef.current);
    }
  }, [newCodes]);
  // 재인증을 거쳐 받으면 재인증 창을 닫는 것과 결과가 한 커밋에 그려질 수 있다. 그때는 위의 초점 이동이 창이 아직 배경에 건
  // inert 때문에 듣지 않는다(WebKit). 창의 정리(inert 풀기)는 이 effect보다 먼저 돌므로 여기서 다시 옮긴다. 초점이 아무 데도
  // 없을 때만 옮겨 사용자가 먼저 옮긴 초점은 빼앗지 않는다
  useEffect(() => {
    const heading = codesHeadingRef.current;
    if (newCodes === null || heading === null) return;
    const active = document.activeElement;
    // eslint-disable-next-line no-restricted-syntax -- 위 이유로 일부러 창의 정리 뒤(useEffect)에 한 번 더 옮긴다
    if (active === null || active === document.body) focusByCode(heading);
  }, [newCodes]);

  const passkeys = useQuery({
    queryKey: apiKey(PASSKEYS_URL),
    queryFn: ({ signal }) => authApi.passkeys(signal),
  });
  const list = passkeys.data ?? [];
  // 이 화면은 주 조회가 없고 구역(패스키, 복구 코드 등)이 따로 불러온다. 패스키 목록이 늦게 오면 구역이 늘어 아래의 버튼을
  // 민다: 처음부터 세어 구역의 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(true);

  /** 알릴 실패. 재인증 취소와 끝난 세션은 공통 함수가 가리고, 나머지는 인증 화면의 문구로 바꾼다 */
  const failureCause = (error: unknown): unknown => {
    if (isReauthRequired(error) || isSessionEnded(error)) return error;
    // 칸이 없는 자리에서 받은 입력 오류는 그 칸의 이유를 보인다
    const reason = isApiError(error, 'validation') ? error.fieldErrors[0]?.message : undefined;
    return reason ?? describeAuthError(error, t);
  };

  /**
   * 대화상자를 닫고 작업을 실행한다. 결과는 그 구역의 상태 줄(`status`)이 알리고, 상태 줄이 없으면 본문 위 알림으로 알린다.
   * 실패는 대화상자에서 시작했거나 상태 줄이 없으면 대화상자로, 아니면 상태 줄로 알린다(`useManageAction().runAt`과 같다)
   */
  const run: RunAction = (action, status) => {
    if (busy) return;
    const inDialog = failures?.hasDialog() === true;
    setDialog(null);
    setBusy(true);
    if (status === undefined) setWorking(true);
    else status.start(t('kasl.account.working'));
    action()
      .then(
        (message) => {
          if (status !== undefined) {
            if (message === null) status.reset();
            else status.finish(message);
          } else if (message !== null) notify(message);
        },
        (error: unknown) => {
          if (status !== undefined && !inDialog) {
            status.fail(failureCause(error), { as: 'action' });
            return;
          }
          status?.reset();
          showFailure(failureCause(error));
        },
      )
      .finally(() => {
        setBusy(false);
        setWorking(false);
      });
  };

  /**
   * 패스키 동작: 대화상자를 닫고 실행한다. 결과는 패스키 구역의 상태 줄이 알린다(같은 화면에 머문다). 상태 줄은 [패스키 추가]
   * 아래에 있어, 추가의 실패는 그 줄이, 목록의 패스키(`passkey`)를 바꾸는 동작의 실패는 오류
   * 대화상자가 알린다. 지금 세션의 패스키를 지우거나 멈춰 로그아웃되면 결과 글이 없다
   */
  const runPasskey = (
    passkey: AdminPasskey | null,
    action: () => Promise<((time: string) => string) | null>,
  ) => {
    if (busy) return;
    setDialog(null);
    setBusy(true);
    passkeyStatus.start(t('kasl.account.working'));
    action()
      .then(
        (text) => {
          if (text === null) {
            passkeyStatus.reset();
            return;
          }
          passkeyStatus.succeed(text);
          focusPasskeys();
        },
        (error: unknown) => {
          if (passkey === null) {
            passkeyStatus.fail(failureCause(error), { as: 'action' });
            return;
          }
          passkeyStatus.reset();
          showFailure(failureCause(error));
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const reload = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: apiKey(PASSKEYS_URL) }),
      refresh(),
    ]);
  };

  /** 지금 세션을 만든 패스키를 지우거나 멈추면 서버가 이 세션을 끝낸다 */
  const afterClosing = async (
    passkey: AdminPasskey,
    message: (time: string) => string,
  ): Promise<((time: string) => string) | null> => {
    if (passkey.current) {
      signedOut();
      return null;
    }
    await reload();
    return message;
  };

  const actions: Record<
    PasskeyAction | 'add',
    (target: AdminPasskey | null, name: string) => void
  > = {
    add: (_target, name) => {
      runPasskey(null, async () => {
        const created = await authApi.addPasskey(name);
        await reload();
        return (time) => t('kasl.account.passkey.added', { name: created.name, time });
      });
    },
    rename: (target, name) => {
      if (target === null) return;
      runPasskey(target, async () => {
        await authApi.renamePasskey(target.id, name);
        await reload();
        return (time) => t('kasl.account.passkey.renamed', { name, time });
      });
    },
    delete: (target) => {
      if (target === null) return;
      runPasskey(target, async () => {
        await authApi.deletePasskey(target.id);
        return afterClosing(target, (time) =>
          t('kasl.account.passkey.deleted', { name: target.name, time }),
        );
      });
    },
    suspend: (target) => {
      if (target === null) return;
      runPasskey(target, async () => {
        await authApi.suspendPasskey(target.id);
        return afterClosing(target, (time) =>
          t('kasl.account.passkey.suspended', { name: target.name, time }),
        );
      });
    },
    resume: (target) => {
      if (target === null) return;
      runPasskey(target, async () => {
        await authApi.resumePasskey(target.id);
        await reload();
        return (time) => t('kasl.account.passkey.resumed', { name: target.name, time });
      });
    },
  };

  const target = dialog !== null && 'passkey' in dialog ? dialog.passkey : null;
  const close = () => {
    setDialog(null);
  };
  const date = (value: string | null | undefined, withTime: boolean) => {
    if (value === null || value === undefined) return t('kasl.account.passkey.never');
    return withTime ? formatDateTime(value, locale) : formatDate(value, locale);
  };

  const selectedTab = tabParam.selected(Object.values(ACCOUNT_TAB));
  // 안내의 링크로 연 탭에는 그 링크가 없어진다: 초점을 열린 탭으로 옮긴다
  const openTab = (tab: string) => {
    tabParam.select(tab);
    focusAfterRender(
      () =>
        tabsRef.current?.querySelector<HTMLElement>('[role="tab"][aria-selected="true"]') ?? null,
    );
  };

  const createDeviceLink = () => {
    run(async () => {
      setDeviceLink(await authApi.deviceLink());
      return null;
    });
  };

  if (newCodes !== null) {
    return (
      <>
        <PageHeader title={t('kasl.account.title')} />
        <h2 ref={codesHeadingRef} tabIndex={-1} className="mb-3 text-xl font-bold">
          {t('kasl.account.codes.newTitle')}
        </h2>
        <p className="mb-3">{t('kasl.account.codes.newBody')}</p>
        <RecoveryCodeList codes={newCodes} />
        <div className="mt-4 print:hidden">
          <Button
            variant="primary"
            onClick={() => {
              setNewCodes(null);
              focusCodesSection();
            }}
          >
            {t('kasl.account.codes.newDone')}
          </Button>
        </div>
      </>
    );
  }

  return (
    <WhenSettled settled={settled}>
      <PageHeader title={t('kasl.account.title')} description={t('kasl.account.description')} />
      <AccountTabReminders selected={selectedTab} onOpen={openTab} />
      <div ref={tabsRef}>
        <AdminTabs
          label={t('kasl.account.tabs')}
          {...(selectedTab === undefined ? {} : { value: selectedTab })}
          onChange={tabParam.select}
          items={[
            {
              id: ACCOUNT_TAB.info,
              label: t('kasl.account.tab.info'),
              panel: (
                <>
                  <Section title={t('kasl.account.info')}>
                    <dl className="flex flex-col gap-2">
                      <div className="flex flex-wrap gap-x-4">
                        <dt className="text-text-muted w-28 shrink-0">
                          {t('kasl.account.displayName')}
                        </dt>
                        <dd>{me.displayName}</dd>
                      </div>
                      <div className="flex flex-wrap gap-x-4">
                        <dt className="text-text-muted w-28 shrink-0">
                          {t('kasl.account.username')}
                        </dt>
                        <dd>{me.username}</dd>
                      </div>
                      <div className="flex flex-wrap gap-x-4">
                        <dt className="text-text-muted w-28 shrink-0">{t('kasl.account.email')}</dt>
                        <dd className="flex flex-wrap items-center gap-2">
                          {me.email ?? t('kasl.account.emailNone')}
                          {(me.email ?? null) !== null && (
                            <StatusBadge tone={me.emailVerified ? 'success' : 'warning'}>
                              {me.emailVerified
                                ? t('kasl.account.emailVerified')
                                : t('kasl.account.emailUnverified')}
                            </StatusBadge>
                          )}
                        </dd>
                      </div>
                      {(me.pendingEmail ?? null) !== null && (
                        <div className="flex flex-wrap gap-x-4">
                          <dt className="text-text-muted w-28 shrink-0">
                            {t('kasl.account.emailPending')}
                          </dt>
                          <dd>{me.pendingEmail}</dd>
                        </div>
                      )}
                      <div className="flex flex-wrap gap-x-4">
                        <dt className="text-text-muted w-28 shrink-0">{t('kasl.account.role')}</dt>
                        <dd className="flex flex-col gap-1">
                          <span>{me.role.name}</span>
                          {!me.superAdmin && (
                            <span className="text-text-muted">{t('kasl.account.role.help')}</span>
                          )}
                        </dd>
                      </div>
                    </dl>
                  </Section>

                  <EmailSection run={run} busy={busy} />

                  <Section title={t('kasl.theme.label')}>
                    <ThemeSelect />
                  </Section>
                </>
              ),
            },
            {
              id: ACCOUNT_TAB.login,
              label: t('kasl.account.tab.login'),
              panel: (
                <>
                  <Section title={t('kasl.account.passkeys')} headingRef={passkeysHeadingRef}>
                    <p>{t('kasl.account.passkeys.help')}</p>
                    {passkeys.isPending && <LoadingState />}
                    {passkeys.isError && (
                      <ErrorState
                        onRetry={() => {
                          void passkeys.refetch();
                        }}
                      />
                    )}
                    {passkeys.data !== undefined && (
                      <ul className="flex flex-col gap-3">
                        {list.map((passkey) => (
                          <li
                            key={passkey.id}
                            className="border-line-strong rounded-card flex flex-wrap items-start justify-between gap-3 border p-4"
                          >
                            <div className="flex min-w-0 flex-col gap-1">
                              <h3 className="flex flex-wrap items-center gap-2 text-lg font-bold">
                                {passkey.name}
                                {passkey.current && (
                                  <StatusBadge tone="info">
                                    {t('kasl.account.passkey.current')}
                                  </StatusBadge>
                                )}
                                {passkey.suspended && (
                                  <StatusBadge tone="warning">
                                    {t('kasl.account.passkey.suspendedBadge')}
                                  </StatusBadge>
                                )}
                                {passkey.synced && (
                                  <StatusBadge>{t('kasl.account.passkey.synced')}</StatusBadge>
                                )}
                              </h3>
                              <p className="text-text-muted">
                                {t('kasl.account.passkey.dates', {
                                  created: date(passkey.createdAt, false),
                                  used: date(passkey.lastUsedAt, true),
                                })}
                              </p>
                            </div>
                            <div className="flex flex-wrap gap-2">
                              <Button
                                size="sm"
                                aria-label={t('kasl.account.passkey.renameOf', {
                                  name: passkey.name,
                                })}
                                onClick={() => {
                                  setDialog({ kind: 'rename', passkey });
                                }}
                              >
                                {t('kasl.account.passkey.rename')}
                              </Button>
                              {/* 일시 중지와 해제는 같은 버튼이 이름만 바꾼다: 누른 뒤에도 초점이 그 자리에 남는다.
                      해제는 부수 효과가 없고 다시 멈추면 되므로 묻지 않는다(재인증이 요청을 지킨다) */}
                              {(passkey.suspended || list.length > 1) && (
                                <Button
                                  size="sm"
                                  aria-label={t(
                                    passkey.suspended
                                      ? 'kasl.account.passkey.resumeOf'
                                      : 'kasl.account.passkey.suspendOf',
                                    { name: passkey.name },
                                  )}
                                  aria-disabled={passkey.suspended && busy ? true : undefined}
                                  onClick={() => {
                                    if (passkey.suspended) actions.resume(passkey, '');
                                    else setDialog({ kind: 'suspend', passkey });
                                  }}
                                >
                                  {t(
                                    passkey.suspended
                                      ? 'kasl.account.passkey.resume'
                                      : 'kasl.account.passkey.suspend',
                                  )}
                                </Button>
                              )}
                              {list.length > 1 && (
                                <Button
                                  size="sm"
                                  variant="danger"
                                  aria-label={t('kasl.account.passkey.deleteOf', {
                                    name: passkey.name,
                                  })}
                                  onClick={() => {
                                    setDialog({ kind: 'delete', passkey });
                                  }}
                                >
                                  {t('kasl.account.passkey.deleteShort')}
                                </Button>
                              )}
                            </div>
                          </li>
                        ))}
                      </ul>
                    )}
                    {passkeys.data !== undefined && list.length === 1 && (
                      <p className="text-text-muted">{t('kasl.account.passkey.lastOne')}</p>
                    )}
                    {list.length < MAX_PASSKEYS && (
                      <div>
                        <Button
                          variant="primary"
                          onClick={() => {
                            setDialog({ kind: 'add' });
                          }}
                        >
                          {t('kasl.account.passkey.add')}
                        </Button>
                      </div>
                    )}
                    <ActionStatus state={passkeyStatus.state} />
                  </Section>

                  <DeviceLinkSection
                    link={deviceLink}
                    onCreate={createDeviceLink}
                    onClose={() => {
                      setDeviceLink(null);
                      void reload();
                    }}
                  />
                  <RecoveryCodesSection
                    headingRef={codesSectionRef}
                    onRegenerate={() => {
                      run(async () => {
                        const { codes } = await authApi.regenerateRecoveryCodes();
                        setNewCodes(codes);
                        await Promise.all([
                          queryClient.invalidateQueries({ queryKey: apiKey(RECOVERY_CODES_URL) }),
                          refresh(),
                        ]);
                        return null;
                      });
                    }}
                  />
                </>
              ),
            },
            {
              id: ACCOUNT_TAB.history,
              label: t('kasl.account.tab.history'),
              panel: (
                <>
                  <LoginHistorySection />

                  <Section title={t('kasl.account.sessions.title')}>
                    <p>{t('kasl.account.sessions.body')}</p>
                    <div>
                      <Button
                        onClick={() => {
                          setDialog({ kind: 'sessions' });
                        }}
                      >
                        {t('kasl.account.sessions.action')}
                      </Button>
                    </div>
                    <ActionStatus state={sessionsStatus.state} />
                  </Section>
                </>
              ),
            },
          ]}
        />
      </div>
      {/* 패스키가 아닌 동작(기기 연결, 복구 코드, 이메일)의 진행. 감춘 탭 안에 두면 알려지지 않으므로 탭 밖에 둔다 */}
      <p role="status">{working ? t('kasl.account.working') : ''}</p>

      {dialog?.kind === 'add' && (
        <NameDialog
          open
          title={t('kasl.account.passkey.add')}
          description={t('kasl.account.passkey.addBody')}
          confirmLabel={t('kasl.setup.action')}
          initialName=""
          onConfirm={(name) => {
            actions.add(null, name);
          }}
          onCancel={close}
        />
      )}
      {dialog?.kind === 'rename' && (
        <NameDialog
          open
          title={t('kasl.account.passkey.rename')}
          description={t('kasl.account.passkey.renameBody', { name: dialog.passkey.name })}
          confirmLabel={t('kasl.account.passkey.rename')}
          initialName={dialog.passkey.name}
          onConfirm={(name) => {
            actions.rename(target, name);
          }}
          onCancel={close}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === 'delete'}
        danger
        title={t('kasl.account.passkey.delete')}
        description={t(
          target?.current === true
            ? 'kasl.account.passkey.deleteCurrentBody'
            : 'kasl.account.passkey.deleteBody',
          { name: target?.name ?? '' },
        )}
        confirmLabel={t('kasl.account.passkey.delete')}
        onConfirm={() => {
          actions.delete(target, '');
        }}
        onCancel={close}
      />
      <ConfirmDialog
        open={dialog?.kind === 'suspend'}
        title={t('kasl.account.passkey.suspend')}
        description={t(
          target?.current === true
            ? 'kasl.account.passkey.suspendCurrentBody'
            : 'kasl.account.passkey.suspendBody',
          { name: target?.name ?? '' },
        )}
        confirmLabel={t('kasl.account.passkey.suspend')}
        onConfirm={() => {
          actions.suspend(target, '');
        }}
        onCancel={close}
      />
      <ConfirmDialog
        open={dialog?.kind === 'sessions'}
        title={t('kasl.account.sessions.action')}
        description={t('kasl.account.sessions.confirm')}
        confirmLabel={t('kasl.account.sessions.action')}
        onConfirm={() => {
          run(async () => {
            const { terminated } = await authApi.terminateOtherSessions();
            return t('kasl.account.sessions.done', { count: terminated });
          }, sessionsStatus);
        }}
        onCancel={close}
      />
    </WhenSettled>
  );
}
