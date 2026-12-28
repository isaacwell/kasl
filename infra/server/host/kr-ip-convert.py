#!/usr/bin/env python3
"""APNIC 할당 통계(delegated-apnic-latest)에서 국내(KR) IPv4·IPv6 대역을 CIDR로 뽑는다.

표준 입력으로 통계 파일을 받고 표준 출력으로 한 줄에 CIDR 하나를 낸다.

통계 파일의 줄: 등록기관|국가|종류|시작|값|날짜|상태
  ipv4의 값은 주소 개수다(2의 거듭제곱이 아닐 수 있어 여러 CIDR로 나눈다).
  ipv6의 값은 접두어 길이다.
외부 라이브러리를 쓰지 않는다(서버의 기본 python3만으로 돈다).
"""

import ipaddress
import sys


def main() -> int:
    v4 = []
    v6 = []
    for line in sys.stdin:
        fields = line.strip().split("|")
        if len(fields) < 7 or fields[1] != "KR" or fields[6] not in ("allocated", "assigned"):
            continue
        kind, start, value = fields[2], fields[3], fields[4]
        if kind == "ipv4":
            first = ipaddress.IPv4Address(start)
            last = ipaddress.IPv4Address(int(first) + int(value) - 1)
            v4.extend(ipaddress.summarize_address_range(first, last))
        elif kind == "ipv6":
            v6.append(ipaddress.IPv6Network(f"{start}/{value}"))
    # 붙어 있는 대역을 합쳐 줄 수를 줄인다
    v4 = list(ipaddress.collapse_addresses(v4))
    v6 = list(ipaddress.collapse_addresses(v6))
    if not v4:
        print("통계 파일에 국내 IPv4 대역이 없습니다", file=sys.stderr)
        return 1
    print("# 국내(KR) IP 대역. 출처: APNIC delegated-apnic-latest")
    for network in v4 + v6:
        print(network)
    return 0


if __name__ == "__main__":
    sys.exit(main())
