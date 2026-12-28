import { useT } from '@isaacwell/kasl/headless';
import { useLegalBlockText } from '@isaacwell/kasl/moderation';
import { TERMS_PATH, useLocalePath } from '@isaacwell/kasl/site';
import { PageTitle, standaloneLinkClass } from '@isaacwell/kasl/site-ui';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { i18n } from '../../i18n.ts';
import type { MemberPostDetail } from './api.ts';

/** 조치한 글의 상세에 보일 글의 키: 조치한 사실을 알린다(정보통신망법 제44조의2, 제44조의3의 공시) */
const measureKey = (post: MemberPostDetail) =>
  post.measure === 'REMOVED' ? 'site.member-post.removed' : 'site.member-post.blocked';

/**
 * 조치한 글의 자리. 기관 요청이나 저작권 게시중단으로 가린 글은 신고 모듈의 공용 문구로 근거와 이의·재개 방법을 알리고,
 * 그 밖의 조치는 조치한 사실만 알린다. 신고로 가린 글의 문장은 글쓴이와 다른 회원에게 각각 맞춘다. 글쓴이에게는 이의를 알릴 곳(이용약관의 문의처)도 보인다. 신고가 있었는지, 신고의 사유와 신고인은 말하지 않는다.
 * 관리자가 개인정보 노출 점검에서 숨긴 글(`HIDDEN`)은 다른 회원에게만 이 자리로 온다: 숨긴 사실만 알리고 까닭은 말하지 않는다
 */
export function MeasuredPost({ post, back }: { post: MemberPostDetail; back: ReactNode }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const legal = useLegalBlockText(post.measure === 'BLOCKED' ? post.blockBasis : null);
  return (
    <>
      <PageTitle>
        {legal !== null ? t('site.member-post.legalBlocked') : t(measureKey(post))}
      </PageTitle>
      <p data-site-member-post-measure="">
        {legal ??
          t(
            post.measure === 'REMOVED'
              ? 'site.member-post.removed.body'
              : post.measure === 'HIDDEN'
                ? 'site.member-post.hidden.body'
                : post.mine
                  ? 'site.member-post.blocked.mine'
                  : 'site.member-post.blocked.body',
          )}
      </p>
      {post.mine && legal === null && (
        <p data-site-member-post-objection="">
          {t('site.member-post.objection')}{' '}
          <Link to={to(TERMS_PATH)} className={standaloneLinkClass}>
            {t('site.member-post.objection.terms')}
          </Link>
        </p>
      )}
      {back}
    </>
  );
}
