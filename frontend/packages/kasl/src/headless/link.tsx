import { type AnchorHTMLAttributes, type ReactNode, createContext, useContext } from 'react';

/** 앱 안의 경로로 가는 링크가 받는 값. `to`는 앱 안의 경로다 */
export interface RenderLinkProps extends Omit<AnchorHTMLAttributes<HTMLAnchorElement>, 'href'> {
  to: string;
}

/**
 * 앱 안의 경로로 가는 링크 요소를 만든다. 부품이 함수로 부르므로 훅을 쓰지 말고 요소만 돌려준다
 * (예: `(props) => <Link {...props} />`).
 */
export type RenderLink = (props: RenderLinkProps) => ReactNode;

/** 라우터가 없을 때: 보통 링크(`<a href={to}>`). 누르면 문서를 새로 받는다 */
const plainLink: RenderLink = ({ to, children, ...rest }) => (
  <a href={to} {...rest}>
    {children}
  </a>
);

const LinkContext = createContext<RenderLink>(plainLink);

/**
 * 부품(`@isaacwell/kasl/ui`의 `LinkButton`·`TextLink`·`Breadcrumb`)이 `to`를 그릴 링크를 정한다.
 * 부품은 특정 라우터에 기대지 않는다. KASL의 화면 레이아웃(`RouterShell`)은 React Router의 `Link`를 넣고,
 * 다른 라우터를 쓰는 앱은 그 라우터의 링크를 넣는다. 넣지 않으면 보통 `<a href>`다.
 */
export function RenderLinkProvider({
  render,
  children,
}: {
  render: RenderLink;
  children: ReactNode;
}) {
  return <LinkContext value={render}>{children}</LinkContext>;
}

/** 지금 쓸 링크 만들기 */
export function useRenderLink(): RenderLink {
  return useContext(LinkContext);
}
