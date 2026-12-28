import { Dialog, DialogDescription, DialogTitle } from '@isaacwell/kasl/headless';
import type { MemberIdentityStart } from '@isaacwell/kasl/member';
import { memberClassNames } from '@isaacwell/kasl/member/site';
import { useId, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { i18n } from '../i18n.ts';

/*
 * 개발 환경 전용 테스트용 본인인증 창. 실제 사이트에서는 업체 연동이 업체의 인증 창(팝업 등)을 연다.
 * 백엔드의 테스트용 업체 연동(`org.example.demo.member.DevIdentityVerifier`, 업체 이름 `dev-test`)과 짝이다:
 * 인증 창에서 고른 사람(`person`)과 요청 번호(`requestId`)를 그대로 결과로 돌려준다.
 * 운영 환경의 백엔드에는 이 업체가 없어(`guardianProviders`가 비어) 이 창은 열리지 않는다.
 */

/** 백엔드 테스트용 업체 연동의 이름(`DevIdentityVerifier.PROVIDER`). 화면에는 `identityLabels`의 이름("시험용")이 보인다 */
export const DEV_IDENTITY_PROVIDER = 'dev-test';

type Person = 'guardian' | 'minor';

/** 이 창의 문구 키(자리 표시가 없는 것만) */
type DevIdentityKey =
  | 'site.devIdentity.title'
  | 'site.devIdentity.notice'
  | 'site.devIdentity.person'
  | 'site.devIdentity.guardian'
  | 'site.devIdentity.minor'
  | 'site.devIdentity.submit'
  | 'site.devIdentity.cancel';

interface DevIdentityDialogProps {
  locale: string;
  onDone: (person: Person) => void;
  onCancel: () => void;
}

function DevIdentityDialog({ locale, onDone, onCancel }: DevIdentityDialogProps) {
  const t = (key: DevIdentityKey): string => i18n.t(locale, key);
  const [person, setPerson] = useState<Person>('guardian');
  const firstRef = useRef<HTMLInputElement>(null);
  const legendId = useId();
  const classNames = memberClassNames;
  return (
    <Dialog
      open
      onClose={onCancel}
      initialFocus={firstRef}
      {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
      {...(classNames.dialogBackdrop === undefined
        ? {}
        : { backdropClassName: classNames.dialogBackdrop })}
    >
      <div lang={locale} className="flex flex-col gap-4" data-site-dev-identity="">
        <DialogTitle className={classNames.dialogTitle}>{t('site.devIdentity.title')}</DialogTitle>
        <DialogDescription>{t('site.devIdentity.notice')}</DialogDescription>
        <fieldset className={classNames.fieldset}>
          <legend id={legendId} className={classNames.legend}>
            {t('site.devIdentity.person')}
          </legend>
          {(['guardian', 'minor'] as const).map((value) => (
            <label key={value} className={classNames.checkRow}>
              <input
                ref={value === 'guardian' ? firstRef : undefined}
                type="radio"
                name="dev-identity-person"
                value={value}
                checked={person === value}
                className={classNames.checkbox}
                onChange={() => {
                  setPerson(value);
                }}
              />
              <span className={classNames.checkLabel}>{t(`site.devIdentity.${value}`)}</span>
            </label>
          ))}
        </fieldset>
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.button}
            onClick={() => {
              onDone(person);
            }}
          >
            {t('site.devIdentity.submit')}
          </button>
          <button type="button" className={classNames.secondaryButton} onClick={onCancel}>
            {t('site.devIdentity.cancel')}
          </button>
        </p>
      </div>
    </Dialog>
  );
}

/**
 * 회원 화면의 `verifyIdentity`(`MemberOptions`): 테스트용 인증 창을 열고, 고른 결과를 업체가 돌려준 값처럼 돌려준다.
 * 창을 닫거나 취소하면 null을 돌려준다(화면은 취소했다고 알리고, 실패로 다루지 않는다).
 */
export function devVerifyIdentity(
  start: MemberIdentityStart,
): Promise<Record<string, string> | null> {
  const locale = document.documentElement.lang === '' ? 'ko' : document.documentElement.lang;
  const host = document.createElement('div');
  document.body.append(host);
  const root = createRoot(host);
  return new Promise<Record<string, string> | null>((resolve) => {
    const close = () => {
      root.unmount();
      host.remove();
    };
    root.render(
      <DevIdentityDialog
        locale={locale}
        onDone={(person) => {
          close();
          resolve({ requestId: start.requestId, person });
        }}
        onCancel={() => {
          close();
          resolve(null);
        }}
      />,
    );
  });
}
