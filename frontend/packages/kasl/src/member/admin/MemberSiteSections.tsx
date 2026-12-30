import { useEffect, useRef } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { useCan, useMe } from '../../admin/auth/AuthProvider.tsx';
import { type MemberDetailSection, useMemberDetailSections } from '../../admin/extensions.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { localize } from '../../i18n/dictionary.ts';
import { useLocale } from '../../i18n/react.tsx';
import { SectionBoundary, useFocusAfterResult } from '../section-parts.tsx';
import { useMemberAdminT } from './messages/index.ts';
import { Section } from './parts.tsx';

/** 사이트의 기능이 회원 상세에 더한 구역들 (`defineFeatureAdmin({ memberDetailSections })`) */
export function MemberSiteSections({ memberId }: { memberId: number }) {
  return useMemberDetailSections().map((section) => (
    <SiteSection key={`${section.id}:${memberId}`} section={section} memberId={memberId} />
  ));
}

/**
 * 구역 하나의 틀. 제목의 수준, 권한, 결과를 알리는 줄, 초점은 여기서 맡고 사이트의 부품은 안쪽만 그린다.
 *
 * 메뉴가 개인정보를 다루는 메뉴로 등록되지 않았으면 부품을 그리지 않는다. 그런 메뉴의 조회 API는 시작 검사가 보지 않고 열람 기록도 남기지
 * 않아, 회원의 정보를 열람한 사실이 말없이 빠진다.
 */
function SiteSection({ section, memberId }: { section: MemberDetailSection; memberId: number }) {
  const t = useMemberAdminT();
  const locale = useLocale();
  const { menus, superAdmin } = useMe();
  const canView = useCan(`${section.menu}:VIEW`);
  const status = useActionStatus();
  const root = useRef<HTMLElement>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  useFocusAfterResult(root, heading, status.state.kind === 'done' ? status.state : null);
  const menu = menus.find((each) => each.key === section.menu);
  // 최고관리자는 등록된 메뉴를 모두 받는다: 없으면 권한이 없는 것이 아니라 등록이 없는 것이다
  const unregistered = menu === undefined ? superAdmin : !menu.personalData;
  const shown = canView || (superAdmin && unregistered);
  useEffect(() => {
    if (!shown || !unregistered) return;
    console.error(
      `회원 상세의 구역 ${section.id}을(를) 표시하지 않습니다. 메뉴 ${section.menu}을(를) 서버에 AdminMenu.site(…).withPersonalData()로 등록하세요`,
    );
  }, [section, shown, unregistered]);
  if (!shown) return null;
  const Content = section.component;
  return (
    <Section title={localize(section.title, locale)} rootRef={root} headingRef={heading}>
      {unregistered ? (
        <Notice tone="warning">{t('kasl.members.section.site.unregistered')}</Notice>
      ) : (
        <>
          <SectionBoundary
            fallback={<Notice tone="danger">{t('kasl.members.section.site.failed')}</Notice>}
          >
            <Content memberId={memberId} status={status} />
          </SectionBoundary>
          <ActionStatus state={status.state} />
        </>
      )}
    </Section>
  );
}
