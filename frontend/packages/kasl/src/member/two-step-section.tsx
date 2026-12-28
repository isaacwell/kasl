import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { apiKey } from '../api/query.ts';
import { useHeadingFocus } from '../headless/a11y/focus.tsx';
import { useForm } from '../headless/form.ts';
import { useReportUnsaved } from '../headless/unsaved.tsx';
import { formatDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import {
  MEMBER_DEVICES_URL,
  MEMBER_PASSKEYS_URL,
  MEMBER_SOCIAL_PROVIDERS_URL,
  type MemberIdentityProof,
} from './api.ts';
import type { PageContext } from './auth-pages.tsx';
import { SubSection } from './extras.tsx';
import { useMemberT } from './messages/index.ts';
import { FormDisclosure, PasswordRow, fieldErrors } from './parts.tsx';
import {
  type CodeSent,
  SecondCheckButtons,
  SecondCheckCode,
  SecondCheckFailure,
  type SecondCheckMethod,
  codeSent,
  useResending,
  useSecondCheckPasskey,
} from './second-check.tsx';
import type { MemberMe } from './types.ts';

interface TwoStepSectionProps extends PageContext {
  me: MemberMe;
  /** 서버가 돌려준 새 내 정보를 화면에 넣고 결과를 알린다 */
  saved: (me: MemberMe | null, message: string) => void;
  /** 이 구역에서 마지막으로 한 일의 결과 */
  status?: string | undefined;
}

/**
 * 내 정보의 2단계 로그인 구역: 지금 상태와 한계를 보이고, 현재 비밀번호와 이메일로 받은 인증 코드를 확인해 켜거나 끈다.
 * 끌 때는 코드 대신 등록한 패스키로 확인해도 된다.
 * 막지 못하는 경우와 이메일을 잃었을 때의 일은 켜기 전에 알아야 하므로 접지 않는다.
 */
export function TwoStepSection({ api, classNames, me, saved, status }: TwoStepSectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const queryClient = useQueryClient();
  const [headingRef, focusHeading] = useHeadingFocus();
  const [sent, setSent] = useState<CodeSent | null>(null);
  const { resending, setResending, focusOnResend } = useResending();
  const { enabled, enabledAt } = me.twoStep;
  const { email } = me;
  // 켤 때는 이메일로 코드를 받을 수 있는지 확인해야 하므로 패스키로 하지 않는다
  const passkey = useSecondCheckPasskey(api, enabled);
  // 켜도 등록된 패스키로는 한 번 더 확인하지 않고 로그인된다. 다른 사람이 등록해 둔 것이 없는지 켜기 전에 보게 한다
  const passkeys = useQuery({
    queryKey: apiKey(MEMBER_PASSKEYS_URL),
    queryFn: () => api.passkeys(),
    enabled: !enabled,
  });
  const registered = passkeys.data ?? [];
  // 소셜 계정 로그인은 켠 사이트에서만 말한다. 모르는 동안과 물어보지 못했을 때는 비밀번호만 말한다
  const social = useQuery({
    queryKey: apiKey(MEMBER_SOCIAL_PROVIDERS_URL),
    queryFn: () => api.socialProviders(),
    staleTime: Infinity,
    retry: false,
    enabled: !enabled,
  });
  const lead =
    (social.data ?? []).length > 0
      ? 'kasl.member.twoStep.lead'
      : 'kasl.member.twoStep.lead.passwordOnly';
  const method = useRef<SecondCheckMethod>('email-code');
  const checkAction = enabled ? 'TWO_STEP_DISABLE' : 'TWO_STEP_ENABLE';
  const change = async (identity: MemberIdentityProof) => {
    const updated = await api.confirmTwoStepSetting(identity, !enabled);
    setSent(null);
    saved(updated, t(enabled ? 'kasl.member.twoStep.done.off' : 'kasl.member.twoStep.done.on'));
    // 켜면 모든 기기의 로그인 유지가 끝난다: 기기 목록을 다시 읽는다
    void queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_DEVICES_URL) });
    focusHeading();
  };
  const form = useForm({
    initialValues: { currentPassword: '' },
    confirmOnly: ['currentPassword'],
    validate: (values) =>
      values.currentPassword === ''
        ? { currentPassword: t('kasl.member.error.currentPasswordRequired') }
        : {},
    onSubmit: (values) =>
      fieldErrors(async () => {
        if (passkey && method.current === 'passkey') {
          const identity = await api.signSecondCheck(values.currentPassword, checkAction);
          form.reset();
          await change(identity);
          return;
        }
        await api.requestSecondCheck(values.currentPassword, checkAction);
        setSent(codeSent(resending));
        setResending(false);
        form.reset();
      }),
  });
  // 코드를 받아 놓고 떠나면 처음부터 다시 해야 한다
  useReportUnsaved(form.changed || sent !== null);
  const password = form.field('currentPassword');
  const action = t(enabled ? 'kasl.member.twoStep.turnOff' : 'kasl.member.twoStep.turnOn');
  return (
    <SubSection
      title={t('kasl.member.twoStep.title')}
      classNames={classNames}
      headingRef={headingRef}
      status={status}
      statusFirst
    >
      <p data-kasl-member-two-step-state="">
        {enabled
          ? t('kasl.member.twoStep.state.on', {
              date: enabledAt === null ? '' : formatDate(enabledAt, locale),
            })
          : t('kasl.member.twoStep.state.off')}
      </p>
      {sent !== null ? (
        <SecondCheckCode
          api={api}
          action={checkAction}
          email={email}
          sent={sent}
          classNames={classNames}
          heading={t(
            enabled ? 'kasl.member.twoStep.codeHeading.off' : 'kasl.member.twoStep.codeHeading.on',
          )}
          submitLabel={action}
          onVerify={(code) => change({ code })}
          onRestart={() => {
            setResending(true);
            setSent(null);
          }}
          onCancel={() => {
            setSent(null);
            saved(null, t('kasl.member.twoStep.cancelled'));
            focusHeading();
          }}
        />
      ) : (
        <>
          {!enabled && <p>{t(lead, { email })}</p>}
          <p>{t('kasl.member.twoStep.noExtra')}</p>
          {!enabled && (
            <>
              <p>{t('kasl.member.twoStep.limit', { email })}</p>
              <p>{t('kasl.member.twoStep.onEffect')}</p>
              {registered.length > 0 && (
                <>
                  <p>{t('kasl.member.twoStep.passkeys', { count: registered.length })}</p>
                  <ul>
                    {registered.map((each) => (
                      <li key={each.id}>
                        {t('kasl.member.passkey.item', {
                          name: each.name,
                          date: formatDate(each.createdAt, locale),
                        })}
                      </li>
                    ))}
                  </ul>
                </>
              )}
            </>
          )}
          <p>{t('kasl.member.twoStep.lostMail')}</p>
          <FormDisclosure label={action} classNames={classNames} open={resending}>
            <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
              <PasswordRow
                label={t('kasl.member.field.currentPassword')}
                autoComplete="current-password"
                {...password}
                inputRef={focusOnResend(password.inputRef)}
                help={t(
                  passkey
                    ? 'kasl.member.secondCheck.passwordHelp'
                    : 'kasl.member.twoStep.passwordHelp',
                  { email },
                )}
                classNames={classNames}
              />
              <SecondCheckFailure error={form.submitError} classNames={classNames} />
              <SecondCheckButtons
                passkey={passkey}
                resending={resending}
                method={method}
                classNames={classNames}
              />
            </form>
          </FormDisclosure>
        </>
      )}
    </SubSection>
  );
}
