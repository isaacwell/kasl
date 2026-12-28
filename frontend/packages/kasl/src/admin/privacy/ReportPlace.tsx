import { HelpParagraph } from '../../ui/form.tsx';
import { TextLink } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { OFFICIAL_SITES } from '../official-sites.ts';

const SITES = { report: OFFICIAL_SITES.privacyPortal, intrusion: OFFICIAL_SITES.boho } as const;

/** 신고할 사이트의 링크(새 창). `report`는 개인정보 유출 신고, `intrusion`은 침해사고 신고다 */
export function ReportSiteLink({ kind }: { kind: keyof typeof SITES }) {
  const t = useKaslAdminT();
  return (
    <TextLink href={SITES[kind]} newWindow data-kasl-report-site={kind}>
      {t(`kasl.privacyIncidents.place.${kind}.link`)}
    </TextLink>
  );
}

/**
 * 신고 기록 칸 위의 안내: 어디에서 어떻게 신고하는지. 신고서에 적을 항목은 (?)에 접어 화면을 길게 만들지 않는다
 * (표준 개인정보 보호지침 제28조 ②~④, 별지 제1호서식)
 */
export function ReportPlace({ kind }: { kind: keyof typeof SITES }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <HelpParagraph
      subject={t(`kasl.privacyIncidents.place.${kind}.subject`)}
      moreHelp={t(`kasl.privacyIncidents.place.${kind}.more`)}
      {...(kind === 'report'
        ? {
            basis: lawBasis(
              'privacyGuideline',
              t('kasl.privacyIncidents.place.report.basis.article'),
              t('kasl.privacyIncidents.place.report.basis.summary'),
            ),
          }
        : {})}
      after={<ReportSiteLink kind={kind} />}
    >
      {t(`kasl.privacyIncidents.place.${kind}`)}
    </HelpParagraph>
  );
}
