import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  MemberSections,
  useMemberSectionsLoaded,
  useSiteMemberSections,
} from '../site/context.tsx';
import { TERMS_PATH, termsVersionPath } from '../site/Terms.tsx';
import { useNavigateWithNotice } from '../site/navigation-notice.tsx';
import {
  type ComponentType,
  type ReactNode,
  useCallback,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { Link, useSearchParams } from 'react-router';
import { type ApiError, hasProblemCode, isApiError } from '../api/errors.ts';
import { apiKey, isLoadFailed } from '../api/query.ts';
import { useFirstLoadsSettled } from '../api/first-loads.ts';
import { focusByCode, useFocusAfterRender, useRemovedRowFocus } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { type FormState, useForm } from '../headless/form.ts';
import { UnsavedInputsProvider, useReportUnsaved, useUnsavedInputs } from '../headless/unsaved.tsx';
import { useAskToLeave } from '../site/LeaveDialog.tsx';
import { useLeaveConfirm } from '../site/leave-confirm.ts';
import { WebAuthnError } from '../site/webauthn.ts';
import { Tabs } from '../headless/Tabs.tsx';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { formatDate, formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberT } from './messages/index.ts';
import { CodeStep } from '../site/code-step.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import {
  MEMBER_LOGIN_PATH,
  MEMBER_ME_TABS,
  MEMBER_ME_TAB_PARAM,
  MEMBER_ME_URL,
  MEMBER_SIGNUP_OPTIONS_URL,
  type MemberMeTab,
  watchSelfCheck,
  type MemberIdentityProof,
} from './api.ts';
import { Frame, type PageContext, SENSITIVE_MEMBERSHIP, meCacheEntry } from './auth-pages.tsx';
import {
  AccessInfoSection,
  DeviceSection,
  IdentitySection,
  PasskeySection,
  SocialSection,
  UsageNoticeSection,
} from './extras.tsx';
import { GuardianConsentStep } from './guardian-step.tsx';
import { InquirySection } from './inquiries.tsx';
import { setMemberHint, useMember } from './MemberSession.tsx';
import { SiteSection } from './site-section.tsx';
import { TermsReagreePanel } from './TermsReagree.tsx';
import { ProvisionNoticeList } from './provision-parts.tsx';
import {
  ChoiceRow,
  ConfirmStep,
  FailureAlert,
  FormDisclosure,
  type MemberClassNames,
  PasswordRow,
  SectionStatus,
  TextRow,
  confirmPasswordError,
  describeFailure,
  emailProblem,
  fieldErrors,
  newPasswordError,
} from './parts.tsx';
import {
  type CodeSent,
  codeSent,
  SecondCheckButtons,
  SecondCheckCode,
  SecondCheckFailure,
  SecondCheckHelp,
  type SecondCheckMethod,
  useResending,
  useSecondCheckPasskey,
} from './second-check.tsx';
import {
  type ExtensionInput,
  ExtensionRow,
  extensionError,
  extensionInput,
  extensionOutput,
} from './extension-fields.tsx';
import { TwoStepSection } from './two-step-section.tsx';
import type {
  MemberContentChoice,
  MemberExtensionOption,
  MemberExtensionValue,
  MemberMe,
  MemberSignupOptions,
} from './types.ts';
import {
  WithdrawalNoticeList,
  chosenKey,
  deleteChoiceKey,
  useWithdrawalNotices,
} from './withdrawal-notices.tsx';

interface SectionProps {
  title: string;
  classNames: MemberClassNames;
  /** 코드로 초점을 옮길 제목의 id. 주면 제목이 초점을 받는다 */
  anchor?: string;
  /** 이 구역에서 마지막으로 한 일의 결과. 구역의 끝에 보인다 */
  status?: string | undefined;
  children: ReactNode;
}

function Section({ title, classNames, anchor, status, children }: SectionProps) {
  const generatedId = useId();
  const id = anchor ?? generatedId;
  return (
    <section aria-labelledby={id} className={classNames.section}>
      <h2
        id={id}
        tabIndex={anchor === undefined ? undefined : -1}
        className={classNames.sectionTitle}
      >
        {title}
      </h2>
      {children}
      {status !== undefined && <SectionStatus message={status} classNames={classNames} />}
    </section>
  );
}

interface PartProps extends PageContext {
  me: MemberMe;
  /** 서버가 돌려준 새 내 정보를 화면에 넣고 결과를 알린다 */
  saved: (me: MemberMe | null, message: string) => void;
}

function SaveButton({ classNames, children }: { classNames: MemberClassNames; children: string }) {
  return (
    <p className={classNames.actions}>
      <button type="submit" className={classNames.secondaryButton}>
        {children}
      </button>
    </p>
  );
}

/**
 * 내 정보의 한 구역을 고치는 폼이 시작한 값과 버전. 저장할 때 이 버전을 보내 다른 탭이나 기기에서 먼저 바꾼 값을 덮어쓰지 않는다.
 *
 * 내 정보는 뒤에서 새로 올 수 있다(다른 구역의 저장, 창으로 돌아올 때의 다시 받기). 이 구역의 값이 그대로면 새 버전을 이어 쓰고,
 * 바뀌었으면 아직 고치지 않은 폼만 새 값으로 채운다. 고치던 폼은 시작한 버전에 남아 저장할 때 409가 된다: 쓴 글을 잃지도, 못 본 값을 덮지도 않는다.
 */
function useEditBase<Values extends object>(
  me: MemberMe,
  read: (me: MemberMe) => Values,
  form: FormState<Values>,
) {
  const [base, setBase] = useState({ values: read(me), version: me.version });
  const same = (a: Values, b: Values) => JSON.stringify(a) === JSON.stringify(b);
  const start = (next: MemberMe) => {
    setBase({ values: read(next), version: next.version });
    form.reset(read(next));
  };
  if (base.version !== me.version) {
    if (same(base.values, read(me))) setBase({ values: base.values, version: me.version });
    else if (same(base.values, form.values)) start(me);
  }
  return { version: base.version, start };
}

/** 저장 실패의 안내. 다른 곳에서 먼저 바꿨으면(409 `conflict`) 할 일과 [최신 내용 다시 불러오기]를 함께 보인다 */
function EditFailure({
  error,
  classNames,
  reload,
}: {
  error: unknown;
  classNames: MemberClassNames;
  reload: () => Promise<void>;
}) {
  const t = useMemberT();
  const [failedFor, setFailedFor] = useState<unknown>(null);
  const conflict = hasProblemCode(error, 'conflict');
  return (
    <>
      <p role="alert" className={error === null ? undefined : classNames.alert}>
        {error !== null ? <ToneIcon tone="danger" /> : null}
        {error === null
          ? ''
          : !conflict
            ? describeFailure(error, t)
            : failedFor === error
              ? t('kasl.member.me.conflict.reloadFailed')
              : `${describeFailure(error, t)} ${t('kasl.member.me.conflict.body')}`}
      </p>
      {conflict && (
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            onClick={(event) => {
              // 누른 버튼은 사라진다: 새 값을 채운 첫 칸으로 초점을 옮긴다
              const first = event.currentTarget
                .closest('form')
                ?.querySelector<HTMLElement>(
                  'input:not([type="hidden"]), textarea, [role="combobox"]',
                );
              reload().then(
                () => {
                  if (first !== null && first !== undefined) focusByCode(first);
                },
                () => {
                  setFailedFor(error);
                },
              );
            }}
          >
            {t('kasl.member.me.conflict.reload')}
          </button>
        </p>
      )}
    </>
  );
}

const profileOf = (me: MemberMe) => ({ nickname: me.nickname });

function ProfileForm({ api, classNames, me, saved }: PartProps) {
  const t = useMemberT();
  const form = useForm({
    initialValues: profileOf(me),
    validate: (values) =>
      values.nickname.trim() === '' ? { nickname: t('kasl.member.error.nicknameRequired') } : {},
    onSubmit: (values) =>
      fieldErrors(async () => {
        const next = await api.updateMe({
          nickname: values.nickname.trim(),
          version: base.version,
        });
        base.start(next);
        saved(next, t('kasl.member.me.saved'));
      }),
  });
  const base = useEditBase(me, profileOf, form);
  useReportUnsaved(form.changed);
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <TextRow
        label={t('kasl.member.field.nickname')}
        help={t('kasl.member.signup.nicknameHelp')}
        autoComplete="nickname"
        {...form.field('nickname')}
        classNames={classNames}
      />
      <EditFailure
        error={form.submitError}
        classNames={classNames}
        reload={async () => {
          const next = await api.me();
          base.start(next);
          saved(next, t('kasl.member.me.conflict.reloaded'));
        }}
      />
      <SaveButton classNames={classNames}>{t('kasl.member.me.profile.save')}</SaveButton>
    </form>
  );
}

/**
 * 동의한 뒤 초점을 받을 자리를 정해 둔다: 그 항목의 [동의](동의하면 [철회]가 된다). 문구가 바뀌어 다시 동의한 버튼은 사라지므로
 * [철회]로, 버튼이 안내 글로 바뀌는 항목(필수 동의)이면 항목 줄로 간다. 누른 버튼은 새 내 정보를 그리면 빠질 수 있어 줄은 그 전에
 * 찾고, 줄 안의 버튼은 돌려준 함수가 그린 뒤에 찾는다
 */
function consentPlace(button: HTMLButtonElement | null): () => HTMLElement | null {
  const row = button?.closest('li') ?? null;
  return () => {
    if (row === null) return null;
    const main = row.querySelector<HTMLElement>('button:not([data-kasl-member-reconsent])');
    if (main !== null) return main;
    row.tabIndex = -1;
    return row;
  };
}

/**
 * 선택 항목의 동의와 철회. 만 14세가 되기 전의 아동 회원은 동의할 때 보호자가 그 자리에서 함께한다(확인 문구 + 휴대폰 본인인증).
 * 철회는 언제든 본인이 한다
 */
function Consents({
  signupOptions,
  savedItem,
  status,
  ...part
}: Omit<PartProps, 'saved'> & {
  signupOptions: MemberSignupOptions | undefined;
  /** `saved`와 같고 결과를 보일 항목을 함께 받는다. 항목이 많으면 구역의 끝은 화면 밖이라 누른 항목 안에 보인다 */
  savedItem: (item: string, me: MemberMe, message: string) => void;
  /** 항목마다 마지막으로 한 일의 결과 */
  status: (item: string) => string | undefined;
}) {
  const { api, classNames, me } = part;
  const t = useMemberT();
  const locale = useLocale();
  const [error, setError] = useState<unknown>(null);
  // 보호자와 함께 동의할 항목(아동 회원이 [동의]를 눌렀다)
  const [withGuardian, setWithGuardian] = useState<string | null>(null);
  // 보호자 구역은 목록 아래에 생긴다: 열면 그 제목으로, 닫으면 누른 [동의]로 초점을 옮긴다
  const guardianTitle = useRef<HTMLHeadingElement>(null);
  const pressed = useRef<HTMLButtonElement | null>(null);
  const focusAfterRender = useFocusAfterRender();
  const agreedPlace = useRef<(() => HTMLElement | null) | null>(null);
  // 새 내 정보는 상태 변경보다 한 렌더 늦게 올 수 있다: 그때 초점을 둔 버튼이 안내 글로 바뀌어 사라졌으면 자리를 다시 찾는다
  useLayoutEffect(() => {
    const place = agreedPlace.current;
    agreedPlace.current = null;
    if (place === null || document.activeElement !== document.body) return;
    const element = place();
    if (element !== null) focusByCode(element);
  }, [me]);
  const focusAgreed = (place: () => HTMLElement | null) => {
    agreedPlace.current = place;
    focusAfterRender(place);
  };
  // 철회하면 입력한 민감정보가 지워지는 항목: 확인 단계를 거친다 (WCAG 3.3.4)
  const [confirmWithdraw, setConfirmWithdraw] = useState<{ item: string; label: string } | null>(
    null,
  );
  const [withdrawing, setWithdrawing] = useState(false);
  const needsGuardian = me.child !== null && me.child.turned14At === null;
  if (me.consents.length === 0) return <p>{t('kasl.member.me.consents.none')}</p>;
  // 민감정보 동의 항목(부가 정보의 `sensitiveConsent`)이 있을 때만 철회하면 지워진다고 알린다
  const sensitiveItems = new Set(
    (signupOptions?.extensions ?? []).map((extension) => extension.sensitiveConsent),
  );
  const hasSensitive = me.consents.some((consent) => sensitiveItems.has(consent.item));
  const agree = (item: string, label: string, button: HTMLButtonElement) => {
    setError(null);
    if (needsGuardian) {
      pressed.current = button;
      setWithGuardian(item);
      focusAfterRender(guardianTitle);
      return;
    }
    const place = consentPlace(button);
    api.agree(item).then((next) => {
      focusAgreed(place);
      savedItem(item, next, t('kasl.member.me.consents.saved', { label }));
    }, setError);
  };
  const withdraw = (item: string, label: string) => {
    setWithdrawing(true);
    api.withdrawConsent(item).then(
      (next) => {
        setWithdrawing(false);
        setConfirmWithdraw(null);
        savedItem(item, next, t('kasl.member.me.consents.withdrawn', { label }));
      },
      (failure: unknown) => {
        setWithdrawing(false);
        setError(failure);
      },
    );
  };
  const pending = me.consents.find((consent) => consent.item === withGuardian);
  const itemStatus = (item: string) => {
    const message = status(item);
    return message === undefined ? null : (
      <SectionStatus message={message} classNames={classNames} />
    );
  };
  return (
    <>
      <ul className={classNames.list}>
        {me.consents.map((consent) => (
          <li key={consent.item}>
            <span>
              {consent.name}:{' '}
              {consent.agreed
                ? t('kasl.member.me.consents.agreed', {
                    date: formatDate(consent.agreedAt ?? '', locale),
                  })
                : t('kasl.member.me.consents.notAgreed')}
            </span>{' '}
            {/* 항목의 이름은 짧은 말이다: 동의하는 내용이 따로 있으면 버튼 앞에 보인다 (개인정보 보호법 제15조 ②) */}
            {consent.label !== consent.name && <p className={classNames.help}>{consent.label}</p>}
            {/* 제공받는 자 목록에서 만든 동의 항목: 다섯 사항을 동의·철회 버튼 앞에 보인다 */}
            {consent.provision !== null && (
              <ProvisionNoticeList provision={consent.provision} classNames={classNames} />
            )}
            {consent.item === SENSITIVE_MEMBERSHIP && consent.agreed ? (
              // 회원 사실 자체가 민감정보인 사이트의 필수 동의: 철회하려면 탈퇴한다
              <span className={classNames.help}>
                {t('kasl.member.me.consents.sensitiveMembership')}
              </span>
            ) : (
              <button
                type="button"
                className={classNames.secondaryButton}
                onClick={(event) => {
                  if (!consent.agreed) {
                    agree(consent.item, consent.name, event.currentTarget);
                    return;
                  }
                  setError(null);
                  // 민감정보 동의의 철회는 입력한 민감정보를 바로 지운다: 확인 단계를 거친다. 다른 동의는 다시 동의하면 되돌아온다
                  if (sensitiveItems.has(consent.item)) {
                    setConfirmWithdraw({ item: consent.item, label: consent.name });
                    return;
                  }
                  withdraw(consent.item, consent.name);
                }}
              >
                {t(
                  consent.agreed
                    ? 'kasl.member.me.consents.withdraw'
                    : 'kasl.member.me.consents.agree',
                  { label: consent.name },
                )}
              </button>
            )}
            {consent.reconsentRequired && (
              <>
                {' '}
                {/* 문구가 바뀐 항목만 새 버전에 다시 동의받는다. 다시 동의하기 전에는 그 항목을 처리하지 않는다 (개인정보 보호법 제15조 ②) */}
                <span className={classNames.help}>{t('kasl.member.me.consents.reconsent')}</span>{' '}
                <button
                  type="button"
                  className={classNames.secondaryButton}
                  data-kasl-member-reconsent=""
                  onClick={(event) => {
                    agree(consent.item, consent.name, event.currentTarget);
                  }}
                >
                  {t('kasl.member.me.consents.agree', { label: consent.name })}
                </button>
              </>
            )}
            {itemStatus(consent.item)}
          </li>
        ))}
      </ul>
      {hasSensitive && <p className={classNames.help}>{t('kasl.member.me.consents.help')}</p>}
      <ConfirmStep
        open={confirmWithdraw !== null}
        title={t('kasl.member.me.consents.withdrawConfirm.title', {
          label: confirmWithdraw?.label ?? '',
        })}
        body={t('kasl.member.me.consents.withdrawConfirm.body')}
        confirmLabel={t('kasl.member.me.consents.withdraw', {
          label: confirmWithdraw?.label ?? '',
        })}
        danger
        busy={withdrawing}
        error={confirmWithdraw === null ? null : error}
        onConfirm={() => {
          if (confirmWithdraw !== null) withdraw(confirmWithdraw.item, confirmWithdraw.label);
        }}
        onCancel={() => {
          setError(null);
          setConfirmWithdraw(null);
        }}
        classNames={classNames}
      />
      {needsGuardian && (
        <p className={classNames.help}>{t('kasl.member.me.consents.withGuardian')}</p>
      )}
      <FailureAlert error={confirmWithdraw === null ? error : null} classNames={classNames} />
      {pending !== undefined && (
        <section data-kasl-member-guardian-item="">
          <h3 ref={guardianTitle} tabIndex={-1} className={classNames.sectionTitle}>
            {t('kasl.member.me.consents.guardianTitle', { label: pending.name })}
          </h3>
          {pending.label !== pending.name && <p className={classNames.help}>{pending.label}</p>}
          <GuardianConsentStep
            context={part}
            providers={signupOptions?.guardianProviders ?? []}
            statementVersion={signupOptions?.guardianStatementVersion ?? ''}
            subject={t('kasl.member.guardian.subject.consent', { label: pending.name })}
            start={(provider, version) => api.startGuardianConsent(pending.item, provider, version)}
            finish={async (provider, response) => {
              const next = await api.finishGuardianConsent(provider, response);
              const place = consentPlace(pressed.current);
              setWithGuardian(null);
              focusAgreed(place);
              savedItem(
                pending.item,
                next,
                t('kasl.member.me.consents.saved', { label: pending.name }),
              );
            }}
          />
          <p className={classNames.actions}>
            <button
              type="button"
              className={classNames.secondaryButton}
              onClick={() => {
                setWithGuardian(null);
                focusAfterRender(pressed);
              }}
            >
              {t('kasl.member.me.consents.guardianCancel')}
            </button>
          </p>
        </section>
      )}
    </>
  );
}

/**
 * "아동 가입" 표시와 "만 14세가 되었습니다". 생년월일을 받지 않으므로 본인이 알린다(가입 때의 나이 확인과 같은 본인 선택).
 * 바꾸면 그 시각이 남고, 그 뒤의 동의는 본인이 한다. 보호자가 전에 한 동의는 그대로 유효하다
 */
function ChildSection({ api, classNames, me, saved }: PartProps) {
  const t = useMemberT();
  const locale = useLocale();
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const turnedRef = useRef<HTMLParagraphElement>(null);
  const focusTurned = useRef(false);
  const child = me.child;
  const turned14At = child?.turned14At ?? null;
  // 바꾸고 나면 연 버튼이 사라진다: 그 자리에 나타난 안내 문단으로 초점을 옮긴다. 새 내 정보는 대화상자를 닫은 렌더보다
  // 늦게 올 수 있어 값이 바뀐 렌더를 기다린다
  useLayoutEffect(() => {
    if (!focusTurned.current || turned14At === null || turnedRef.current === null) return;
    focusTurned.current = false;
    focusByCode(turnedRef.current);
  }, [turned14At]);
  if (child === null) return null;
  return (
    <div className={classNames.notice} data-kasl-member-child="">
      <ToneIcon tone="info" />
      <div className={NOTICE_BODY_CLASS}>
        <p>{t('kasl.member.me.child.mark', { date: formatDate(child.consentedAt, locale) })}</p>
        {child.turned14At === null ? (
          <>
            <p>{t('kasl.member.me.child.help')}</p>
            <p className={classNames.actions}>
              <button
                type="button"
                className={classNames.secondaryButton}
                onClick={() => {
                  setConfirming(true);
                }}
              >
                {t('kasl.member.me.child.turned14')}
              </button>
            </p>
            <ConfirmStep
              open={confirming}
              title={t('kasl.member.me.child.confirm.title')}
              body={t('kasl.member.me.child.confirm')}
              confirmLabel={t('kasl.member.me.child.confirmYes')}
              busy={busy}
              error={error}
              onConfirm={() => {
                setBusy(true);
                setError(null);
                api.turned14().then(
                  (next) => {
                    setBusy(false);
                    setConfirming(false);
                    focusTurned.current = true;
                    saved(next, t('kasl.member.me.child.done'));
                  },
                  (failure: unknown) => {
                    setBusy(false);
                    setError(failure);
                  },
                );
              }}
              onCancel={() => {
                setError(null);
                setConfirming(false);
              }}
              classNames={classNames}
            />
          </>
        ) : (
          <p ref={turnedRef} tabIndex={-1}>
            {t('kasl.member.me.child.turnedAt', { date: formatDateTime(child.turned14At, locale) })}
          </p>
        )}
      </div>
    </div>
  );
}

interface ExtensionFormProps extends PartProps {
  extension: MemberExtensionOption;
}

function ExtensionForm({ api, classNames, me, saved, extension }: ExtensionFormProps) {
  const t = useMemberT();
  const locale = useLocale();
  const valuesOf = (from: MemberMe): Record<string, ExtensionInput> => {
    const current = from.extensions[extension.key] ?? null;
    return Object.fromEntries(
      extension.fields.map((item) => [item.name, extensionInput(item, current?.[item.name])]),
    );
  };
  const consented =
    extension.sensitiveConsent === null ||
    me.consents.some((consent) => consent.item === extension.sensitiveConsent && consent.agreed);
  // 민감정보 칸은 별도 동의가 있어야 적을 수 있다(동의는 위의 "동의 관리"에서 한다)
  const fields = extension.fields.filter((item) => !item.sensitive || consented);
  const form = useForm<Record<string, ExtensionInput>>({
    initialValues: valuesOf(me),
    validate: (values) => {
      const errors: Record<string, string> = {};
      for (const item of fields) {
        const error = extensionError(item, values[item.name], item.requiredToSave, locale, t);
        if (error !== undefined) errors[item.name] = error;
      }
      return errors;
    },
    onSubmit: async (values) => {
      const stored = me.extensions[extension.key] ?? null;
      const value: MemberExtensionValue = {};
      for (const item of fields) {
        value[item.name] = extensionOutput(item, values[item.name], stored?.[item.name]);
      }
      try {
        const next = await api.updateExtension(extension.key, value, base.version);
        base.start(next);
        saved(next, t('kasl.member.me.saved'));
      } catch (error) {
        if (!isApiError(error, 'validation')) throw error;
        const errors: Record<string, string> = {};
        const prefix = `extensions.${extension.key}`;
        for (const fieldError of error.fieldErrors) {
          const name = fieldError.field.startsWith(`${prefix}.`)
            ? fieldError.field.slice(prefix.length + 1)
            : (fields[0]?.name ?? '');
          errors[name] ??= fieldError.message;
        }
        return errors;
      }
      return undefined;
    },
  });
  const base = useEditBase(me, valuesOf, form);
  useReportUnsaved(form.changed);
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      {fields.map((item) => (
        <ExtensionRow
          key={item.name}
          field={item}
          required={item.requiredToSave}
          binding={form.field(item.name)}
          classNames={classNames}
        />
      ))}
      {!consented && <p className={classNames.help}>{t('kasl.member.me.extension.needConsent')}</p>}
      <EditFailure
        error={form.submitError}
        classNames={classNames}
        reload={async () => {
          const next = await api.me();
          base.start(next);
          saved(next, t('kasl.member.me.conflict.reloaded'));
        }}
      />
      <SaveButton classNames={classNames}>{t('kasl.member.me.extension.save')}</SaveButton>
    </form>
  );
}

function EmailForm({
  api,
  classNames,
  me,
  saved,
  left,
}: PartProps & { left: (message: string, path?: string) => void }) {
  const t = useMemberT();
  // 새 주소로 코드를 보낸 주소와 시각. 지금 비밀번호는 들고 있지 않는다: 다시 받을 때 다시 넣는다
  const [pending, setPending] = useState<(CodeSent & { email: string }) | null>(null);
  // 2단계 로그인을 켠 회원은 새 주소로 코드를 보내기 전에 지금 이메일의 코드나 등록한 패스키로 한 번 더 확인한다
  const secondCheck = me.twoStep.enabled;
  const passkey = useSecondCheckPasskey(api, secondCheck);
  const method = useRef<SecondCheckMethod>('email-code');
  const [checking, setChecking] = useState<(CodeSent & { newEmail: string }) | null>(null);
  // [코드 다시 받기]로 돌아온 앞 단계이면 비밀번호 칸으로 초점을 옮기고 다시 넣으라고 안내한다
  const { resending, setResending, focusOnResend } = useResending();
  // 코드 단계를 그만두면 그 단계의 버튼이 사라진다: 이 구역의 제목으로 옮긴다
  const [, focusHeading] = useRemovedRowFocus(EMAIL_HEADING_ID);
  /** 새 주소로 코드를 보낸다. 이미 가입된 주소인지는 알려 주지 않는다: 어느 주소든 같은 단계로 간다 */
  const sendToNew = async (identity: MemberIdentityProof, email: string, resent: boolean) => {
    await api.requestEmailChange(identity, email);
    // 다시 받아 왔으면 코드 단계가 "새 코드를 보냈다"를 보이고 읽어 준다
    setPending({ email, ...codeSent(resent) });
    setChecking(null);
  };
  const form = useForm({
    initialValues: { currentPassword: '', newEmail: '' },
    confirmOnly: ['currentPassword'],
    validate: (values) => {
      const errors: Record<string, string> = {};
      if (values.currentPassword === '') {
        errors['currentPassword'] = t('kasl.member.error.currentPasswordRequired');
      }
      const email = emailProblem(values.newEmail, t);
      if (email !== undefined) errors['newEmail'] = email;
      else if (values.newEmail.trim().toLowerCase() === me.email) {
        errors['newEmail'] = t('kasl.member.me.email.same');
      }
      return errors;
    },
    onSubmit: (values) =>
      fieldErrors(async () => {
        const { currentPassword } = values;
        const newEmail = values.newEmail.trim();
        if (!secondCheck) {
          await sendToNew({ currentPassword }, newEmail, resending);
        } else if (passkey && method.current === 'passkey') {
          await sendToNew(
            await api.signSecondCheck(currentPassword, 'EMAIL_CHANGE'),
            newEmail,
            false,
          );
        } else {
          await api.requestSecondCheck(currentPassword, 'EMAIL_CHANGE');
          setChecking({ newEmail, ...codeSent(resending) });
        }
        setResending(false);
        form.reset();
      }),
  });
  // 코드를 받아 놓고 떠나면 처음부터 다시 해야 한다: 코드를 넣는 단계도 마치지 않은 입력이다
  useReportUnsaved(form.changed || checking !== null || pending !== null);
  const { field, reset } = form;
  const cancel = () => {
    setPending(null);
    setChecking(null);
    saved(null, t('kasl.member.me.email.cancelled'));
    focusHeading();
  };
  // 새 코드를 받는 요청에도 지금 비밀번호가 든다: 주소는 채워 두고 비밀번호만 다시 받는다
  const restart = (newEmail: string) => {
    reset({ currentPassword: '', newEmail });
    setResending(true);
    setPending(null);
    setChecking(null);
  };
  if (checking !== null) {
    return (
      <SecondCheckCode
        api={api}
        action="EMAIL_CHANGE"
        email={me.email}
        sent={checking}
        classNames={classNames}
        heading={t('kasl.member.me.email.checkStep')}
        submitLabel={t('kasl.member.me.email.checkSubmit')}
        onVerify={(code) => sendToNew({ code }, checking.newEmail, false)}
        onRestart={() => {
          restart(checking.newEmail);
        }}
        onCancel={cancel}
      />
    );
  }
  if (pending !== null) {
    return (
      <CodeStep
        email={pending.email}
        sentAt={pending.sentAt}
        resent={pending.resent}
        classNames={classNames}
        heading={t('kasl.member.me.email.codeStep')}
        headingLevel={3}
        submitLabel={t('kasl.member.me.email.confirm')}
        note={t('kasl.member.me.email.registeredNotice')}
        describeFailure={(error) => describeFailure(error, t)}
        onVerify={async (code) => {
          await api.confirmEmailChange(code);
          // 이메일이 바뀌면 그 회원의 세션이 모두 끝난다: 로그인 화면으로 가서 새 이메일로 다시 로그인하라고 보인다
          left(t('kasl.member.me.email.changed'), MEMBER_LOGIN_PATH);
        }}
        onExtend={() => api.extendEmailChangeCode()}
        onRestart={() => {
          restart(pending.email);
        }}
        onChangeEmail={cancel}
      />
    );
  }
  const password = field('currentPassword');
  return (
    <>
      <p className={classNames.help}>{t('kasl.member.me.email.help', { email: me.email })}</p>
      {secondCheck && (
        <SecondCheckHelp email={me.email} subject={t('kasl.member.secondCheck.email')} />
      )}
      {/* 코드를 다시 받으러 돌아왔으면 펼친 채로 둔다(비밀번호 칸으로 초점이 간다) */}
      <FormDisclosure
        label={t('kasl.member.me.email.open')}
        classNames={classNames}
        open={resending}
      >
        <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
          <TextRow
            label={t('kasl.member.field.newEmail')}
            type="email"
            autoComplete="email"
            {...field('newEmail')}
            classNames={classNames}
          />
          <PasswordRow
            label={t('kasl.member.field.currentPassword')}
            autoComplete="current-password"
            {...password}
            inputRef={focusOnResend(password.inputRef)}
            help={
              resending
                ? t('kasl.member.me.email.resendHelp')
                : secondCheck
                  ? t(
                      passkey
                        ? 'kasl.member.secondCheck.passwordHelp'
                        : 'kasl.member.twoStep.passwordHelp',
                      { email: me.email },
                    )
                  : undefined
            }
            classNames={classNames}
          />
          <SecondCheckFailure error={form.submitError} classNames={classNames} />
          {secondCheck ? (
            <SecondCheckButtons
              passkey={passkey}
              resending={resending}
              method={method}
              classNames={classNames}
            />
          ) : (
            <SaveButton classNames={classNames}>
              {resending ? t('kasl.code.resend') : t('kasl.member.me.email.submit')}
            </SaveButton>
          )}
        </form>
      </FormDisclosure>
    </>
  );
}

function PasswordForm({
  api,
  classNames,
  saved,
  rule,
}: PartProps & { rule: { min: number; max: number } }) {
  const t = useMemberT();
  const form = useForm({
    initialValues: { currentPassword: '', newPassword: '', newPasswordConfirm: '' },
    confirmOnly: ['currentPassword'],
    validate: (values) => {
      const errors: Record<string, string> = {};
      if (values.currentPassword === '') {
        errors['currentPassword'] = t('kasl.member.error.currentPasswordRequired');
      }
      const password = newPasswordError(values.newPassword, rule, t);
      if (password !== undefined) errors['newPassword'] = password;
      const confirm = confirmPasswordError(values.newPassword, values.newPasswordConfirm, t);
      if (confirm !== undefined) errors['newPasswordConfirm'] = confirm;
      return errors;
    },
    onSubmit: (values) =>
      fieldErrors(async () => {
        await api.changePassword(values.currentPassword, values.newPassword);
        form.reset();
        saved(null, t('kasl.member.me.password.done'));
      }),
  });
  useReportUnsaved(form.changed);
  return (
    <FormDisclosure label={t('kasl.member.me.password.open')} classNames={classNames}>
      <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
        <PasswordRow
          label={t('kasl.member.field.currentPassword')}
          autoComplete="current-password"
          {...form.field('currentPassword')}
          classNames={classNames}
        />
        <PasswordRow
          label={t('kasl.member.field.newPassword')}
          autoComplete="new-password"
          help={t('kasl.member.password.rule', rule)}
          moreHelp={t('kasl.member.password.rule.more')}
          {...form.field('newPassword')}
          classNames={classNames}
        />
        <PasswordRow
          label={t('kasl.member.field.newPasswordConfirm')}
          autoComplete="new-password"
          help={t('kasl.member.password.confirmHelp')}
          {...form.field('newPasswordConfirm')}
          classNames={classNames}
        />
        <FailureAlert error={form.submitError} classNames={classNames} />
        <SaveButton classNames={classNames}>{t('kasl.member.me.password.submit')}</SaveButton>
      </form>
    </FormDisclosure>
  );
}

function WithdrawalForm({
  api,
  classNames,
  me,
  left,
}: PageContext & { me: MemberMe; left: (message: string) => void }) {
  const t = useMemberT();
  const notices = useWithdrawalNotices(api.withdrawalNotices);
  // 2단계 로그인을 켠 회원은 되돌릴 수 없는 탈퇴 전에 지금 이메일의 코드나 등록한 패스키로 한 번 더 확인한다
  const secondCheck = me.twoStep.enabled;
  const passkey = useSecondCheckPasskey(api, secondCheck);
  const method = useRef<SecondCheckMethod>('email-code');
  const [checking, setChecking] = useState<
    (CodeSent & { contentChoice: MemberContentChoice }) | null
  >(null);
  const { resending, setResending, focusOnResend } = useResending();
  // 입력을 다 맞게 채우면 바로 탈퇴하지 않고 고른 것을 다시 보여 확인받는다 (WCAG 3.3.4: 되돌릴 수 없는 삭제)
  const [review, setReview] = useState<{
    currentPassword: string;
    contentChoice: MemberContentChoice;
    byCode: boolean;
  } | null>(null);
  const [leaving, setLeaving] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  // 패스키 창을 닫았거나 패스키로 확인하지 못했다: 다른 방법을 선택할 수 있게 대화상자를 닫고 폼 끝에 보인다
  const [passkeyError, setPasskeyError] = useState<unknown>(null);
  // 코드 단계를 그만두면 그 단계의 버튼이 사라진다: 이 구역의 제목으로 옮긴다
  const [, focusHeading] = useRemovedRowFocus(WITHDRAW_HEADING_ID);
  const form = useForm<{ currentPassword: string; contentChoice: MemberContentChoice | '' }>({
    // 글의 처리에는 기본값이 없다: 회원이 직접 고른다
    initialValues: { currentPassword: '', contentChoice: '' },
    confirmOnly: ['currentPassword'],
    validate: (values) => {
      const errors: Record<string, string> = {};
      if (values.contentChoice === '')
        errors['contentChoice'] = t('kasl.member.error.contentChoice');
      if (values.currentPassword === '') {
        errors['currentPassword'] = t('kasl.member.error.currentPasswordRequired');
      }
      return errors;
    },
    onSubmit: (values) => {
      if (values.contentChoice === '') return;
      setFailure(null);
      setPasskeyError(null);
      setReview({
        currentPassword: values.currentPassword,
        contentChoice: values.contentChoice,
        byCode: secondCheck && !(passkey && method.current === 'passkey'),
      });
    },
  });
  useReportUnsaved(form.changed || checking !== null);
  const withdraw = async (identity: MemberIdentityProof, contentChoice: MemberContentChoice) => {
    await api.withdraw(identity, contentChoice);
    left(t('kasl.member.me.withdraw.done'));
  };
  const proceed = async ({
    currentPassword,
    contentChoice,
    byCode,
  }: NonNullable<typeof review>) => {
    if (byCode) {
      await api.requestSecondCheck(currentPassword, 'WITHDRAW');
      setChecking({ contentChoice, ...codeSent(resending) });
      setResending(false);
      setReview(null);
      setLeaving(false);
      form.reset({ currentPassword: '', contentChoice });
      return;
    }
    await withdraw(
      secondCheck ? await api.signSecondCheck(currentPassword, 'WITHDRAW') : { currentPassword },
      contentChoice,
    );
  };
  const confirm = () => {
    if (review === null) return;
    setLeaving(true);
    setFailure(null);
    proceed(review).catch((error: unknown) => {
      setLeaving(false);
      // 비밀번호가 틀렸으면(칸의 오류) 대화상자를 닫고 폼의 그 칸에 보이며 초점을 옮긴다. 그 밖의 실패는 대화상자 안에 보인다
      const errors = fieldErrorsFromApi<{ currentPassword: string; contentChoice: string }>(error);
      if (errors?.currentPassword !== undefined || errors?.contentChoice !== undefined) {
        setReview(null);
        form.showErrors(errors);
        return;
      }
      if (error instanceof WebAuthnError) {
        setReview(null);
        setPasskeyError(error);
        return;
      }
      setFailure(error);
    });
  };
  const chosen = (contentChoice: MemberContentChoice | undefined) =>
    t(chosenKey(notices, contentChoice));
  if (checking !== null) {
    const { contentChoice } = checking;
    return (
      <>
        <p>
          {t('kasl.member.me.withdraw.confirm.body')} {chosen(contentChoice)}
        </p>
        <WithdrawalNoticeList loaded={notices} classNames={classNames} confirming />
        <SecondCheckCode
          api={api}
          action="WITHDRAW"
          email={me.email}
          sent={checking}
          classNames={classNames}
          heading={t('kasl.member.me.withdraw.checkStep')}
          submitLabel={t('kasl.member.me.withdraw.submit')}
          onVerify={(code) => withdraw({ code }, contentChoice)}
          onRestart={() => {
            setResending(true);
            setChecking(null);
          }}
          onCancel={() => {
            setChecking(null);
            focusHeading();
          }}
        />
      </>
    );
  }
  const password = form.field('currentPassword');
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <p className={classNames.help}>{t('kasl.member.me.withdraw.help')}</p>
      {secondCheck && (
        <SecondCheckHelp email={me.email} subject={t('kasl.member.secondCheck.withdraw')} />
      )}
      <ChoiceRow
        legend={t('kasl.member.me.withdraw.content.legend')}
        choices={[
          {
            value: 'KEEP',
            label: t('kasl.member.me.withdraw.content.keep'),
            // 남긴 글은 나와 이어지는 기록이 남지 않는다: 고르는 순간에 알린다
            description: t('kasl.member.me.withdraw.content.keepNotice'),
          },
          { value: 'DELETE', label: t(deleteChoiceKey(notices)) },
        ]}
        {...form.field('contentChoice')}
        classNames={classNames}
      />
      <WithdrawalNoticeList loaded={notices} classNames={classNames} />
      <PasswordRow
        label={t('kasl.member.field.currentPassword')}
        autoComplete="current-password"
        {...password}
        inputRef={focusOnResend(password.inputRef)}
        help={
          secondCheck
            ? t(
                passkey
                  ? 'kasl.member.secondCheck.passwordHelp'
                  : 'kasl.member.twoStep.passwordHelp',
                { email: me.email },
              )
            : undefined
        }
        classNames={classNames}
      />
      <SecondCheckFailure error={passkeyError ?? form.submitError} classNames={classNames} />
      {secondCheck ? (
        <SecondCheckButtons
          passkey={passkey}
          resending={resending}
          method={method}
          classNames={classNames}
        />
      ) : (
        <p className={classNames.actions}>
          <button type="submit" className={classNames.dangerButton ?? classNames.secondaryButton}>
            {t('kasl.member.me.withdraw.submit')}
          </button>
        </p>
      )}
      <ConfirmStep
        open={review !== null}
        title={t('kasl.member.me.withdraw.confirm.title')}
        body={
          <>
            {t('kasl.member.me.withdraw.confirm.body')} {chosen(review?.contentChoice)}
            {review?.byCode === true && (
              <> {t('kasl.member.me.withdraw.confirm.code', { email: me.email })}</>
            )}
            <WithdrawalNoticeList loaded={notices} classNames={classNames} confirming />
          </>
        }
        confirmLabel={t(
          review?.byCode === true
            ? 'kasl.member.twoStep.sendCode'
            : 'kasl.member.me.withdraw.submit',
        )}
        danger={review?.byCode !== true}
        busy={leaving}
        error={failure}
        onConfirm={confirm}
        onCancel={() => {
          setReview(null);
          setFailure(null);
        }}
        classNames={classNames}
      />
    </form>
  );
}

/** 회원 탈퇴 구역의 제목 id. 코드 단계를 그만두면 초점이 여기로 온다 */
const WITHDRAW_HEADING_ID = 'kasl-me-withdraw';

/** 이메일 변경 구역의 제목 id. 코드 단계를 그만두면 초점이 여기로 온다 */
const EMAIL_HEADING_ID = 'kasl-me-email';

const isMeTab = (value: string | null): value is MemberMeTab =>
  (MEMBER_ME_TABS as readonly (string | null)[]).includes(value);

/** 결과를 보이는 자리(`:` 앞의 이름)가 있는 탭. 여기에 없는 자리(약관·처리방침 안내)의 결과는 탭 위에 보인다 */
const PLACE_TABS: Readonly<Record<string, MemberMeTab>> = {
  profile: 'profile',
  consent: 'profile',
  extension: 'profile',
  'site-profile': 'profile',
  'site-records': 'records',
  'usage-notice': 'records',
  email: 'security',
  password: 'security',
  'two-step': 'security',
  passkey: 'security',
  devices: 'security',
  social: 'security',
  identity: 'security',
};

/**
 * 탭 하나의 내용. 처음 열 때 마운트되어 그때 불러오고, 그 구역들의 첫 응답이 모두 올 때까지 감춘다(늦게 온 응답이 누르려던 칸을
 * 밀지 않게). 열지 않은 탭의 응답은 기다리지 않는다. 감춘 동안에도 구역은 마운트되어 불러오고, 보일 때는 내용 칸의 배치를 그대로 쓴다.
 */
function TabContent({
  loading: Loading,
  pageShown,
  children,
}: {
  loading: ComponentType;
  /** 화면이 보이는지. 화면이 불러오는 중을 이미 보이고 있으면 여기에 또 두지 않는다(두 번 읽힌다) */
  pageShown: boolean;
  children: ReactNode;
}) {
  const settled = useFirstLoadsSettled(true);
  return (
    <>
      {pageShown && !settled && <Loading />}
      <div className={settled ? 'contents' : undefined} hidden={!settled}>
        {children}
      </div>
    </>
  );
}

/**
 * 내 정보 (`/member/me`): 열람, 수정, 동의 철회, 이메일·비밀번호 변경, 탈퇴를 회원이 직접 한다.
 * 구역이 열 개를 넘어 탭 넷으로 나눈다. 꼭 봐야 하는 안내(약관, 처리방침)와 로그아웃은 탭 위에 늘 보인다.
 * 선택한 탭은 주소(`?tab=`)에 있다. 한 번 연 탭은 감추기만 하므로 입력하던 내용이 탭을 옮겨도 남는다.
 * 로그인하지 않았으면 로그인으로 가는 안내를 보인다(저절로 옮기지 않는다).
 */
export function MePage(context: PageContext) {
  const { api, options, classNames } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const to = useLocalePath();
  const locale = useLocale();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const member = useMember(api, true);
  const signupOptions = useQuery({
    queryKey: apiKey(MEMBER_SIGNUP_OPTIONS_URL),
    queryFn: () => api.signupOptions(),
  });
  // 마지막으로 한 일의 결과와 그 구역. 누른 구역에 보인다: 맨 위에만 두면 좁은 화면에서 보이지 않는다
  // 답이 오기 전에 다른 탭으로 옮겼으면(`above`) 그 구역은 감춰져 있으므로 탭 위에 보인다
  const [status, setStatus] = useState<{
    place: string;
    message: string;
    above?: boolean;
  } | null>(null);
  const statusRef = useRef<HTMLParagraphElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const [error, setError] = useState<unknown>(null);
  // 지금 비밀번호를 한도만큼 틀려 서버가 이 세션을 끝냈다: 서버가 풀어낸 안내. 글이 없으면 빈 문자열
  const [ended, setEnded] = useState<string | null>(null);
  const sessionEnded = useCallback(
    (failure: ApiError) => {
      setMemberHint(false);
      queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(null));
      setEnded(failure.detail ?? '');
    },
    [queryClient],
  );
  const watched = useMemo(() => watchSelfCheck(api, sessionEnded), [api, sessionEnded]);
  const [params, setParams] = useSearchParams();
  const requestedTab = params.get(MEMBER_ME_TAB_PARAM);
  const selected = isMeTab(requestedTab) ? requestedTab : MEMBER_ME_TABS[0];
  // 한 번이라도 연 탭. 처음 열 때 마운트하고 그 뒤로는 감추기만 한다
  const [opened, setOpened] = useState<readonly MemberMeTab[]>([selected]);
  if (!opened.includes(selected)) setOpened([...opened, selected]);
  // 늦게 온 결과를 어디에 보일지는 요청한 때가 아니라 답이 온 때의 탭으로 한 번 정한다. 그 뒤에 탭을 옮겨도 자리는 그대로다
  if (status !== null && status.above === undefined) {
    const tab = PLACE_TABS[status.place.split(':')[0] ?? ''];
    setStatus({ ...status, above: tab !== selected });
  }
  // 탭마다 폼이 여럿이다: 저장하지 않은 입력을 모아 떠나기 전에 한 번 묻는다. 탭을 옮길 때는 입력이 남으므로 묻지 않는다
  const unsaved = useUnsavedInputs();
  const leaveMessage = t('kasl.member.me.leaveConfirm');
  const askToLeave = useAskToLeave();
  const { allowNext } = useLeaveConfirm(unsaved.any, leaveMessage, {
    // 세션이 끝나 로그인하러 갈 때는 묻지 않는다: 남아 있어도 저장할 수 없다
    keptAfterSession: true,
  });
  // 처음 연 탭의 첫 응답이 모두 올 때까지 감춘다
  const sectionsLoaded = useMemberSectionsLoaded();
  const siteSections = useSiteMemberSections();
  const settled = useFirstLoadsSettled(
    sectionsLoaded && member.data !== undefined && member.data.me !== null,
  );

  const title = t('kasl.member.me.title');
  // 제목은 불러오기 전에도 있다(첫 HTML의 `<h1>`, 이동한 뒤 초점이 갈 곳)
  if (member.isPending) {
    return (
      <Frame name="me" title={title} classNames={classNames} ready={false}>
        {/* 아래 본문과 같은 자리(첫째 자식)에 두어 불러오는 중이 한 번만 마운트되고 한 번만 읽힌다 */}
        <Loading />
        {null}
      </Frame>
    );
  }
  if (isLoadFailed(member)) return <Failed onRetry={() => void member.refetch()} />;
  const { me } = member.data;
  if (me === null) {
    return (
      <Frame name="me" title={title} classNames={classNames}>
        {ended === null ? (
          <p className={classNames.notice}>
            <ToneIcon tone="info" />
            {t('kasl.member.me.loginNeeded')}
          </p>
        ) : (
          // 폼이 사라지므로 까닭을 여기서 알린다. 로그인은 잠기지 않았다: 바로 다시 로그인할 수 있다
          <p role="alert" className={classNames.alert}>
            <ToneIcon tone="danger" />
            {ended === '' ? t('kasl.member.me.selfCheckLimit') : ended}
          </p>
        )}
        <p className={classNames.actions}>
          <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link}>
            {t('kasl.member.login.title')}
          </Link>
        </p>
      </Frame>
    );
  }

  const saveAt = (place: string, next: MemberMe | null, message: string) => {
    if (next !== null) {
      queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(next));
    }
    setStatus({ place, message });
    announce(message);
  };
  const statusOf = (place: string) =>
    status?.place === place && status.above === false ? status.message : undefined;
  /** 다른 파일의 구역(패스키, 기기 등)에 주는 것: 결과를 알리는 함수와 그 구역에 보일 결과 */
  const notifyAt = (place: string) => ({
    notify: (message: string) => {
      saveAt(place, null, message);
    },
    status: statusOf(place),
  });
  // 로그아웃·탈퇴·이메일 변경: 결과는 옮겨 간 화면의 안내 자리에 보이고 낭독기로도 읽힌다
  const leave = (message: string, path = options.afterLogout ?? '/') => {
    // 세션이 이미 끝났다: 남은 입력은 저장할 수 없으므로 묻지 않는다
    allowNext();
    setMemberHint(false);
    queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(null));
    void navigateWithNotice(to(path), message);
  };
  // 지금 비밀번호를 받는 구역에는 지켜보는 API를 준다
  const guarded = { ...context, api: watched };
  const partAt = (place: string) => ({
    ...guarded,
    me,
    saved: (next: MemberMe | null, message: string) => {
      saveAt(place, next, message);
    },
  });
  // 누른 안내와 함께 버튼이 사라지는 결과와 감춰진 탭의 결과는 맨 위에 보인다
  const topStatus = status?.above === true ? status.message : undefined;
  const rule = {
    min: signupOptions.data?.passwordMinLength ?? 15,
    max: signupOptions.data?.passwordMaxLength ?? 128,
  };
  /** 사이트의 기능이 그 탭에 더한 구역 (`defineFeature({ memberSections })`) */
  const siteSectionsOf = (tab: 'profile' | 'records') =>
    siteSections
      .filter((section) => section.tab === tab)
      .map((section) => (
        <SiteSection
          key={section.id}
          section={section}
          classNames={classNames}
          {...notifyAt(`site-${tab}:${section.id}`)}
        />
      ));
  const panels: Record<MemberMeTab, ReactNode> = {
    profile: (
      <>
        <Section
          title={t('kasl.member.me.profile.title')}
          classNames={classNames}
          status={statusOf('profile')}
        >
          <dl className={classNames.list}>
            <dt className={classNames.term}>{t('kasl.member.field.email')}</dt>
            <dd className={classNames.value}>{me.email}</dd>
            <dt className={classNames.term}>{t('kasl.member.me.profile.joined')}</dt>
            <dd className={classNames.value}>{formatDate(me.createdAt, locale)}</dd>
            <dt className={classNames.term}>{t('kasl.member.me.profile.lastLogin')}</dt>
            <dd className={classNames.value}>
              {me.lastLoginAt === null
                ? t('kasl.member.me.profile.never')
                : formatDateTime(me.lastLoginAt, locale)}
            </dd>
            <dt className={classNames.term}>{t('kasl.member.me.terms.title')}</dt>
            <dd className={classNames.value} data-kasl-member-me-terms="">
              {t('kasl.member.me.terms.agreed', {
                version: me.terms.agreedVersion,
                date: formatDate(me.terms.agreedAt, locale),
              })}{' '}
              <NewWindowLink href={to(TERMS_PATH)} className={classNames.link}>
                {t('kasl.member.me.terms.view')}
              </NewWindowLink>
              {/* 다시 동의한 뒤에는 재동의 구역이 사라진다: 전에 동의한 버전과 취소를 요청하는 길을 여기서 보인다 */}
              {me.terms.previousAgreements.length > 0 && (
                <div data-kasl-member-me-terms-previous="">
                  <p>
                    {t('kasl.member.me.terms.previous', {
                      versions: me.terms.previousAgreements
                        .map(({ version, agreedAt }) =>
                          t('kasl.member.me.terms.record', {
                            version,
                            date: formatDate(agreedAt, locale),
                          }),
                        )
                        .join(', '),
                    })}
                  </p>
                  <p>
                    {t('kasl.member.me.terms.minorCancel')}
                    {me.terms.previousAgreements.length > 1 &&
                      ` ${t('kasl.member.me.terms.minorCancel.many')}`}
                  </p>
                </div>
              )}
            </dd>
          </dl>
          <ChildSection {...partAt('profile')} />
          <ProfileForm {...partAt('profile')} />
        </Section>
        <Section title={t('kasl.member.me.consents.title')} classNames={classNames}>
          <Consents
            {...guarded}
            me={me}
            signupOptions={signupOptions.data}
            savedItem={(item, next, message) => {
              saveAt(`consent:${item}`, next, message);
            }}
            status={(item) => statusOf(`consent:${item}`)}
          />
        </Section>
        {(signupOptions.data?.extensions ?? []).map((extension) => (
          <Section
            key={extension.key}
            title={t('kasl.member.me.extension.title')}
            classNames={classNames}
            status={statusOf(`extension:${extension.key}`)}
          >
            {me.unreadableExtensions.includes(extension.key) ? (
              // 빈칸으로 보이면 저장할 때 남아 있던 값이 지워진다: 양식 대신 까닭을 알린다
              <p className={classNames.notice} data-kasl-member-extension-unreadable="">
                <ToneIcon tone="warning" />
                {t('kasl.member.me.extension.unreadable')}
              </p>
            ) : (
              // 값이 바뀌면(동의 철회로 칸이 비워지는 것 포함) 폼을 새 값으로 다시 만든다
              <ExtensionForm
                // 동의가 바뀌면 보이는 칸이 달라져 새로 시작한다. 값이 바뀐 것은 폼이 스스로 가린다(쓰던 글을 버리지 않는다)
                key={JSON.stringify(me.consents)}
                {...partAt(`extension:${extension.key}`)}
                extension={extension}
              />
            )}
          </Section>
        ))}
        {siteSectionsOf('profile')}
      </>
    ),
    records: (
      <>
        <InquirySection context={context} />
        <AccessInfoSection {...context} />
        <UsageNoticeSection {...context} {...notifyAt('usage-notice')} />
        {/* 선택 모듈의 내 정보 구역(댓글 알림 등, `SiteLayoutParts.memberSections`) */}
        <MemberSections />
        {siteSectionsOf('records')}
      </>
    ),
    security: (
      <>
        <Section
          title={t('kasl.member.me.email.title')}
          classNames={classNames}
          anchor={EMAIL_HEADING_ID}
          status={statusOf('email')}
        >
          <EmailForm {...partAt('email')} left={leave} />
        </Section>
        <Section
          title={t('kasl.member.me.password.title')}
          classNames={classNames}
          status={statusOf('password')}
        >
          <PasswordForm {...partAt('password')} rule={rule} />
        </Section>
        <TwoStepSection {...partAt('two-step')} status={statusOf('two-step')} />
        <PasskeySection {...guarded} me={me} {...notifyAt('passkey')} />
        {/* 로그인 유지를 끈 사이트에는 기기 목록이 없다(API도 404). 설정을 받은 뒤에만 그린다 */}
        {signupOptions.data?.keepLoginEnabled === true && (
          <DeviceSection {...context} {...notifyAt('devices')} />
        )}
        <SocialSection {...guarded} {...notifyAt('social')} />
        <IdentitySection {...context} {...notifyAt('identity')} />
      </>
    ),
    withdraw: (
      <Section
        title={t('kasl.member.me.withdraw.title')}
        classNames={classNames}
        anchor={WITHDRAW_HEADING_ID}
      >
        <WithdrawalForm {...guarded} me={me} left={leave} />
      </Section>
    ),
  };
  return (
    <Frame
      name="me"
      title={title}
      lead={t('kasl.member.me.lead', { nickname: me.nickname })}
      classNames={classNames}
      ready={settled}
    >
      {!settled && <Loading />}
      {/* 처음 연 탭의 첫 응답이 모두 올 때까지 감춘다. 감춘 동안에도 구역은 마운트되어 불러온다. 보일 때는 틀의 배치를 그대로 쓴다 */}
      {/* 다른 탭에서 다른 회원이 로그인하면 처음부터 다시 그린다: 앞 회원이 입력하던 것이 그 회원에게 보이지 않게 */}
      <div key={me.id} className={settled ? 'contents' : undefined} hidden={!settled}>
        {/* 처리방침 변경 확인과 바뀐 이용약관 동의의 결과(누른 안내가 사라진다), 답이 오기 전에 떠난 탭의 결과. 다른 결과는 누른 구역에 보인다 */}
        {topStatus !== undefined && (
          <p ref={statusRef} tabIndex={-1} className={classNames.notice} data-kasl-member-status="">
            <ToneIcon tone="info" />
            {topStatus}
          </p>
        )}
        {me.terms.agreementRequired && me.terms.currentVersion !== null && (
          <TermsReagreePanel
            api={api}
            me={me}
            version={me.terms.currentVersion}
            classNames={classNames}
            onRefreshed={(next) => {
              queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(next));
            }}
            onAgreed={(next, message) => {
              saveAt('terms', next, message);
              // 동의 구역이 버튼과 함께 사라진다: 결과를 적은 줄로 옮긴다
              focusAfterRender(statusRef);
            }}
          />
        )}
        {/* 불리한 변경은 시행되기 전에 미리 알린다: 시행되면 다시 동의할 때까지 내 정보 밖의 회원 기능이 막힌다 */}
        {me.terms.upcomingAdverse !== null && (
          <p className={classNames.notice} data-kasl-member-terms-upcoming="">
            <ToneIcon tone="info" />
            <span>
              {t('kasl.member.me.terms.upcomingAdverse', {
                version: me.terms.upcomingAdverse.version,
                date: formatDate(me.terms.upcomingAdverse.effectiveFrom, locale),
              })}{' '}
              <NewWindowLink
                href={to(termsVersionPath(me.terms.upcomingAdverse.version))}
                className={classNames.link}
              >
                {t('kasl.member.me.terms.upcomingLink')}
              </NewWindowLink>
            </span>
          </p>
        )}
        {me.policy.reconsentRequired && (
          <div className={classNames.notice} data-kasl-member-policy="">
            <ToneIcon tone="info" />
            <div className={NOTICE_BODY_CLASS}>
              <p>
                {t('kasl.member.me.policy.changed')}{' '}
                <NewWindowLink
                  href={to(options.privacyPath ?? '/privacy')}
                  className={classNames.link}
                >
                  {t('kasl.privacy.title')}
                </NewWindowLink>
              </p>
              <button
                type="button"
                className={classNames.secondaryButton}
                onClick={() => {
                  api.acknowledgePolicy().then((next) => {
                    saveAt('policy', next, t('kasl.member.me.policy.acknowledged'));
                    // 안내가 버튼과 함께 사라진다: 결과를 적은 줄로 옮긴다
                    focusAfterRender(statusRef);
                  }, setError);
                }}
              >
                {t('kasl.member.me.policy.acknowledge')}
              </button>
            </div>
          </div>
        )}
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            onClick={() => {
              // 로그아웃한 뒤에는 돌이킬 수 없으므로 보내기 전에 묻는다
              const logout = () => {
                api.logout().then(() => {
                  leave(t('kasl.member.me.logout.done'));
                }, setError);
              };
              if (unsaved.any) askToLeave({ message: leaveMessage, onLeave: logout });
              else logout();
            }}
          >
            {t('kasl.member.me.logout.action')}
          </button>
        </p>
        <FailureAlert error={error} classNames={classNames} />
        <UnsavedInputsProvider inputs={unsaved}>
          <Tabs
            label={title}
            value={selected}
            // 처음 여는 탭은 내용을 불러온다: 화살표로 지나가는 탭을 열지 않고 Enter나 Space로 연다
            activation="manual"
            onChange={(id) => {
              if (id === selected) return;
              // 이동 기록을 쌓지 않는다(관리자 화면의 탭과 같다): 뒤로 가기는 앞의 탭이 아니라 앞의 화면으로 가고, 다른 화면에서 뒤로 오면
              // 보던 탭이 열린다. 바로 그려야 초점이 간 탭이 Tab을 받는다
              setParams(
                (current) => {
                  const next = new URLSearchParams(current);
                  next.set(MEMBER_ME_TAB_PARAM, id);
                  return next;
                },
                { replace: true, flushSync: true },
              );
            }}
            {...(classNames.tabs === undefined ? {} : { classNames: classNames.tabs })}
            items={MEMBER_ME_TABS.map((tab) => ({
              id: tab,
              label: t(`kasl.member.me.tab.${tab}`),
              panel: opened.includes(tab) ? (
                <TabContent loading={Loading} pageShown={settled}>
                  {panels[tab]}
                </TabContent>
              ) : null,
            }))}
          />
        </UnsavedInputsProvider>
      </div>
    </Frame>
  );
}
