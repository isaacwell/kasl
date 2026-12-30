import { useId, useRef, useState } from 'react';
import { localize } from '../i18n/dictionary.ts';
import { useLocale } from '../i18n/react.tsx';
import type { MemberSection } from '../site/define.ts';
import { ToneIcon } from '../ui/Alert.tsx';
import { useMemberT } from './messages/index.ts';
import { type MemberClassNames, SectionStatus } from './parts.tsx';
import { SectionBoundary, useFocusAfterResult } from './section-parts.tsx';

interface SiteSectionProps {
  section: MemberSection;
  classNames: MemberClassNames;
  /** 이 구역에서 마지막으로 한 일의 결과 */
  status: string | undefined;
  notify: (message: string) => void;
}

/**
 * 사이트의 기능이 내 정보에 더하는 구역의 틀 (`defineFeature({ memberSections })`). 제목의 수준, 결과를 알리는 자리, 초점은 여기서 맡고
 * 사이트의 부품은 안쪽만 그린다.
 */
export function SiteSection({ section, classNames, status, notify }: SiteSectionProps) {
  const t = useMemberT();
  const locale = useLocale();
  const id = useId();
  const root = useRef<HTMLElement>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  const [notified, setNotified] = useState(0);
  useFocusAfterResult(root, heading, notified === 0 ? null : notified);
  const Content = section.component;
  return (
    <section
      ref={root}
      aria-labelledby={id}
      className={classNames.section}
      data-kasl-member-section={section.id}
    >
      <h2 ref={heading} id={id} tabIndex={-1} className={classNames.sectionTitle}>
        {localize(section.title, locale)}
      </h2>
      <SectionBoundary
        fallback={
          <p role="alert" className={classNames.alert}>
            <ToneIcon tone="danger" />
            {t('kasl.member.me.section.failed')}
          </p>
        }
      >
        <Content
          notify={(message) => {
            notify(message);
            setNotified((count) => count + 1);
          }}
        />
      </SectionBoundary>
      {status !== undefined && <SectionStatus message={status} classNames={classNames} />}
    </section>
  );
}
