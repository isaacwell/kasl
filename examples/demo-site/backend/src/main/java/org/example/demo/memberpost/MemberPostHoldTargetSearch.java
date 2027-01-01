package org.example.demo.memberpost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 자동 삭제 보류 등록 화면의 회원 글 찾기. 글은 SQL로 찾고, 글쓴이의 이름은 지금 닉네임으로 채운다: 글 테이블에는 회원 번호만 있다.
 */
final class MemberPostHoldTargetSearch implements RetentionHoldTargetSearch {

    private final RetentionHoldTargetSearch posts;

    private final MemberPostRepository repository;

    private final MemberLookup members;

    MemberPostHoldTargetSearch(RetentionHoldTargetSearch posts, MemberPostRepository repository,
            MemberLookup members) {
        this.posts = posts;
        this.repository = repository;
        this.members = members;
    }

    @Override
    public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
        PageResponse<RetentionHoldCandidate> found = posts.search(query, page);
        Map<Long, Long> authors = repository.authorsOf(found.items()
                .stream()
                .map(RetentionHoldCandidate::id)
                .toList());
        Map<Long, String> nicknames = members.nicknames(authors.values());
        return found.map(post -> withAuthor(post, authors, nicknames));
    }

    @Override
    public Optional<RetentionHoldCandidate> find(long id) {
        return posts.find(id)
                .map(post -> {
                    Map<Long, Long> authors = repository.authorsOf(List.of(id));
                    return withAuthor(post, authors, members.nicknames(authors.values()));
                });
    }

    @Override
    public void verify() {
        posts.verify();
    }

    private static RetentionHoldCandidate withAuthor(RetentionHoldCandidate post, Map<Long, Long> authors,
            Map<Long, String> nicknames) {
        Long author = authors.get(post.id());
        return new RetentionHoldCandidate(post.id(), post.label(), author == null ? null : nicknames.get(author),
                post.date(), post.statusKey(), post.detail());
    }
}
