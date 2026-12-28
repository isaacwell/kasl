package dev.isaacwell.kasl.web;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * AI 크롤러(학습용 수집 봇과 AI 서비스가 페이지를 읽는 봇)를 어떻게 대할지.
 */
@ModuleApi
public enum AiCrawlerPolicy {

    /** robots.txt에서 알려진 AI 크롤러를 모두 막는다(기본). */
    BLOCK,

    /** 막지 않는다. 고객사가 공개 글의 학습 사용을 허용한 경우다. */
    ALLOW
}
