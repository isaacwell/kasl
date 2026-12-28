import { useLocation, useSearchParams } from 'react-router';
import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import {
  PRIVACY_REQUESTS_PATH,
  PRIVACY_REQUEST_RETURN_PARAM,
  privacyRequestPath,
} from './requests-api.ts';

/**
 * 정보주체 요구의 상세에서 기록(회원 등)의 관리 화면으로 왔을 때, 그 화면 위에 "정보주체 요구 N번으로 돌아가기"를 둔다
 * (삭제 요구를 처리한 뒤 요구 화면을 다시 찾지 않게). 주소의 `privacyRequest` 쿼리가 있을 때만 보인다
 */
export function PrivacyRequestReturn() {
  const t = useKaslAdminT();
  const [params] = useSearchParams();
  const { pathname } = useLocation();
  const raw = params.get(PRIVACY_REQUEST_RETURN_PARAM);
  if (raw === null || !/^[1-9][0-9]{0,17}$/u.test(raw)) return null;
  if (pathname.startsWith(PRIVACY_REQUESTS_PATH)) return null;
  const id = Number(raw);
  return (
    <div className="mb-4" data-kasl-privacy-request-return="">
      <Notice
        tone="info"
        actions={
          <TextLink to={privacyRequestPath(id)}>
            {t('kasl.privacyRequests.return.link', { id })}
          </TextLink>
        }
      >
        {t('kasl.privacyRequests.return.body', { id })}
      </Notice>
    </div>
  );
}
