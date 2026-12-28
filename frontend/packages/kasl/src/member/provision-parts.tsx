import { formatDate } from '../i18n/format.ts';
import { type MemberMessageKey, useMemberT } from './messages/index.ts';
import type { MemberClassNames } from './parts.tsx';
import type { components } from './generated/schema.ts';

/*
 * 회원 화면의 제공 관련 조각: 근거의 쉬운 말, 목록에서 만든 동의 항목의 다섯 사항(개인정보 보호법 제17조 ② 1~5호),
 * 내 정보 열람의 계속 제공 줄. 공개 화면이라 조문 인용 없이 쉬운 말로 쓴다.
 */

type Schemas = components['schemas'];
type T = ReturnType<typeof useMemberT>;
type BasisArticle = Schemas['MemberProvision']['basisArticle'];
/** 목록에서 만든 동의 항목의 고지 사항 */
export type MemberProvisionNotice = Schemas['MemberProvisionNotice'];
/** 계속 제공 한 줄 */
export type MemberContinuousProvision = Schemas['ContinuousProvision'];

/** 목적 외 이용·제공(제18조 제2항)의 호를 쉬운 말로 */
const A18_ITEMS = {
  1: 'kasl.member.accessInfo.basis.A18_2.1',
  2: 'kasl.member.accessInfo.basis.A18_2.2',
  3: 'kasl.member.accessInfo.basis.A18_2.3',
  5: 'kasl.member.accessInfo.basis.A18_2.5',
  6: 'kasl.member.accessInfo.basis.A18_2.6',
  7: 'kasl.member.accessInfo.basis.A18_2.7',
  8: 'kasl.member.accessInfo.basis.A18_2.8',
  9: 'kasl.member.accessInfo.basis.A18_2.9',
  10: 'kasl.member.accessInfo.basis.A18_2.10',
} as const satisfies Readonly<Record<number, MemberMessageKey>>;
type A18Key = (typeof A18_ITEMS)[keyof typeof A18_ITEMS];

/** 제공 근거의 쉬운 말: "본인의 동의에 따라", "다른 법률의 특별한 규정에 따라" */
export function memberBasisText(t: T, article: BasisArticle, item: number | null): string {
  switch (article) {
    case 'A18_2': {
      const key = item === null ? undefined : (A18_ITEMS as Readonly<Record<number, A18Key>>)[item];
      return key === undefined ? t('kasl.member.accessInfo.basis.A18_2') : t(key);
    }
    case 'WARRANT':
      return t('kasl.member.accessInfo.basis.WARRANT');
    case 'A17_1_1':
      return t('kasl.member.accessInfo.basis.A17_1_1');
    case 'A17_1_2':
      return t('kasl.member.accessInfo.basis.A17_1_2');
    case 'A17_4':
      return t('kasl.member.accessInfo.basis.A17_4');
  }
}

/**
 * 목록에서 만든 동의 항목의 다섯 사항: 제공받는 자(연락처), 목적, 항목, 보유·이용 기간, 거부할 권리와 불이익.
 * 가입 화면과 내 정보의 동의 항목 문구 아래에 둔다. 동의하기 전에 늘 보인다(접지 않는다).
 */
export function ProvisionNoticeList({
  provision,
  classNames,
  id,
}: {
  provision: MemberProvisionNotice;
  classNames: MemberClassNames;
  id?: string;
}) {
  const t = useMemberT();
  const rows: [string, string][] = [
    [
      t('kasl.member.provision.recipient'),
      provision.contact === null
        ? provision.recipient
        : t('kasl.member.provision.recipientWithContact', {
            recipient: provision.recipient,
            contact: provision.contact,
          }),
    ],
    [t('kasl.member.provision.purpose'), provision.purpose],
    [t('kasl.member.provision.items'), provision.items],
    [t('kasl.member.provision.retention'), provision.retention ?? t('kasl.member.provision.none')],
    [t('kasl.member.provision.refusal'), provision.refusalDisadvantage],
  ];
  return (
    <dl id={id} className={classNames.list} data-kasl-member-provision-notice="">
      {rows.map(([label, value]) => (
        <div key={label}>
          <dt className={classNames.label}>{label}</dt>
          <dd className="whitespace-pre-line">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

/** 내 정보 열람의 계속 제공 줄: 받는 자·목적·항목·기간, 동의 근거면 동의한 기간 */
export function ContinuousLines({
  lines,
  classNames,
  locale,
}: {
  lines: readonly MemberContinuousProvision[];
  classNames: MemberClassNames;
  locale: string;
}) {
  const t = useMemberT();
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  if (lines.length === 0) return null;
  return (
    <>
      <h3 className={classNames.label}>{t('kasl.member.accessInfo.continuous')}</h3>
      <p className={classNames.help}>{t('kasl.member.accessInfo.continuous.lead')}</p>
      <ul className={classNames.list} data-kasl-member-continuous="">
        {lines.map((line) => (
          <li key={line.recipientId}>
            {t('kasl.member.accessInfo.continuous.item', {
              recipient: line.recipient,
              items: line.items,
              purpose: line.purpose,
              basis: memberBasisText(t, line.basisArticle, line.basisItem),
              period:
                line.endedOn === null
                  ? t('kasl.member.accessInfo.continuous.since', { from: day(line.startedOn) })
                  : t('kasl.member.accessInfo.continuous.between', {
                      from: day(line.startedOn),
                      to: day(line.endedOn),
                    }),
            })}
            {line.consentPeriods.length > 0 && (
              <ul className={classNames.list}>
                {line.consentPeriods.map((period) => (
                  <li key={`${period.version}-${period.agreedAt}`}>
                    {period.withdrawnAt === null
                      ? t('kasl.member.accessInfo.consent.now', {
                          from: formatDate(period.agreedAt, locale),
                        })
                      : t('kasl.member.accessInfo.consent.between', {
                          from: formatDate(period.agreedAt, locale),
                          to: formatDate(period.withdrawnAt, locale),
                        })}
                  </li>
                ))}
              </ul>
            )}
          </li>
        ))}
      </ul>
    </>
  );
}
