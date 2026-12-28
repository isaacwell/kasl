import { Link, useLocation } from 'react-router';
import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import {
  PRIVACY_PROVISIONS_PATH,
  PROVISION_RECIPIENTS_PATH,
  type ProvisionBasisArticle,
  type ProvisionBasisView,
} from './provisions-api.ts';

/*
 * 제공 기록·대장과 제공받는 자 목록이 함께 쓰는 조각: 근거 표기(조문·호), 판단 글 칸의 이름, 두 화면을 오가는 탭.
 * 호의 목록과 고를 수 있는지는 서버의 프로필(`ProvisionProfile.bases`)을 따른다. 여기는 이름만 든다.
 */

type T = ReturnType<typeof useKaslAdminT>;

/** 제18조 제2항의 호 이름 */
const A18_ITEMS: Readonly<Record<number, KaslAdminPlainKey>> = {
  1: 'kasl.privacyProvisions.basisItem.A18_2.1',
  2: 'kasl.privacyProvisions.basisItem.A18_2.2',
  3: 'kasl.privacyProvisions.basisItem.A18_2.3',
  5: 'kasl.privacyProvisions.basisItem.A18_2.5',
  6: 'kasl.privacyProvisions.basisItem.A18_2.6',
  7: 'kasl.privacyProvisions.basisItem.A18_2.7',
  8: 'kasl.privacyProvisions.basisItem.A18_2.8',
  9: 'kasl.privacyProvisions.basisItem.A18_2.9',
  10: 'kasl.privacyProvisions.basisItem.A18_2.10',
};

/** 제15조 제1항의 호 이름(제17조 제1항 제2호 제공에서 그 정보를 모은 근거) */
const A15_ITEMS: Readonly<Record<number, KaslAdminPlainKey>> = {
  2: 'kasl.privacyProvisions.basisItem.A17_1_2.2',
  3: 'kasl.privacyProvisions.basisItem.A17_1_2.3',
  4: 'kasl.privacyProvisions.basisItem.A17_1_2.4',
  5: 'kasl.privacyProvisions.basisItem.A17_1_2.5',
  6: 'kasl.privacyProvisions.basisItem.A17_1_2.6',
  7: 'kasl.privacyProvisions.basisItem.A17_1_2.7',
};

/** 판단 글 칸의 이름(시행령 제14조의2 ①의 네 고려 사항, 제15조 ① 6호의 정당한 이익) */
export const JUDGEMENT_FIELDS: Readonly<
  Record<string, { label: KaslAdminPlainKey; help: KaslAdminPlainKey }>
> = {
  relevance: {
    label: 'kasl.privacyProvisions.judgement.relevance',
    help: 'kasl.privacyProvisions.judgement.relevance.help',
  },
  predictability: {
    label: 'kasl.privacyProvisions.judgement.predictability',
    help: 'kasl.privacyProvisions.judgement.predictability.help',
  },
  harm: {
    label: 'kasl.privacyProvisions.judgement.harm',
    help: 'kasl.privacyProvisions.judgement.harm.help',
  },
  safeguards: {
    label: 'kasl.privacyProvisions.judgement.safeguards',
    help: 'kasl.privacyProvisions.judgement.safeguards.help',
  },
  legitimateInterest: {
    label: 'kasl.privacyProvisions.judgement.legitimateInterest',
    help: 'kasl.privacyProvisions.judgement.legitimateInterest.help',
  },
};

/** 판단 글 칸의 화면 이름. 모르는 칸은 서버의 이름 그대로 */
export function judgementLabel(t: T, name: string): string {
  const known = JUDGEMENT_FIELDS[name];
  return known === undefined ? name : t(known.label);
}

/** 호 하나의 이름: "제2호(다른 법률의 특별한 규정)". 호가 없는 조문이면 빈 글 */
export function basisItemLabel(t: T, article: ProvisionBasisArticle, item: number | null): string {
  if (item === null) return '';
  const key =
    article === 'A18_2' ? A18_ITEMS[item] : article === 'A17_1_2' ? A15_ITEMS[item] : undefined;
  return key === undefined ? String(item) : t(key);
}

/**
 * 근거의 표기: "영장", "제17조 제1항 제1호(정보주체의 동의)", "제17조 제1항 제2호(제15조 제1항 제2호)", "제17조 제4항",
 * "제18조 제2항 제2호(다른 법률의 특별한 규정)". 제공하지 않은 요청은 근거가 없다: "해당 없음(제공하지 않음)"
 */
export function basisLabel(
  t: T,
  article: ProvisionBasisArticle | null,
  item: number | null,
): string {
  if (article === null) return t('kasl.privacyProvisions.basis.none');
  switch (article) {
    case 'A17_1_2':
      return t('kasl.privacyProvisions.basis.A17_1_2', { n: item ?? 0 });
    case 'A18_2':
      return t('kasl.privacyProvisions.basis.A18_2', { item: basisItemLabel(t, article, item) });
    case 'WARRANT':
      return t('kasl.privacyProvisions.basis.WARRANT');
    case 'A17_1_1':
      return t('kasl.privacyProvisions.basis.A17_1_1');
    case 'A17_4':
      return t('kasl.privacyProvisions.basis.A17_4');
  }
}

/** 프로필에서 그 조문의 호(차례대로). 공공기관만 쓰는 호는 선택지에 두지 않고, 번호가 건너뛰는 이유는 칸의 도움말이 알린다 */
export function itemsOf(
  bases: readonly ProvisionBasisView[],
  article: ProvisionBasisArticle,
): ProvisionBasisView[] {
  return bases.filter((view) => view.article === article && view.item !== null && !view.publicOnly);
}

/** 고를 수 없는 호의 이유: 계약(제15조 ① 4호)으로 모은 정보 */
export function unselectableReason(t: T, view: ProvisionBasisView): string | undefined {
  return view.contract ? t('kasl.privacyProvisions.basis.contract') : undefined;
}

/**
 * 제공 대장 메뉴의 탭 둘: 제공 기록 | 제공받는 자 목록. 화면을 옮기는 링크라 `tablist`가 아니라 내비게이션이고,
 * 지금 화면은 `aria-current="page"`와 굵은 글씨·밑줄로 보인다(색만으로 구분하지 않는다).
 */
export function ProvisionTabs() {
  const t = useKaslAdminT();
  const { pathname } = useLocation();
  const onRecipients = pathname.startsWith(PROVISION_RECIPIENTS_PATH);
  const tabs = [
    {
      to: PRIVACY_PROVISIONS_PATH,
      label: t('kasl.privacyProvisions.tab.records'),
      current: !onRecipients,
    },
    {
      to: PROVISION_RECIPIENTS_PATH,
      label: t('kasl.privacyProvisions.tab.recipients'),
      current: onRecipients,
    },
  ];
  return (
    <nav
      aria-label={t('kasl.privacyProvisions.tab.label')}
      className="mb-6"
      data-kasl-provision-tabs=""
    >
      <ul className="border-line flex flex-wrap gap-x-6 gap-y-1 border-b">
        {tabs.map((tab) => (
          <li key={tab.to}>
            <Link
              to={tab.to}
              aria-current={tab.current ? 'page' : undefined}
              className="text-text hover:not-aria-[current=page]:kasl-overlay-fill -mb-px inline-flex min-h-10 items-center border-b-4 border-transparent px-2 no-underline aria-[current=page]:border-current aria-[current=page]:font-bold"
            >
              {tab.label}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
