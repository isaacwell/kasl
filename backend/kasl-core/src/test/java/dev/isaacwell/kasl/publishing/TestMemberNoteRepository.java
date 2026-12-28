package dev.isaacwell.kasl.publishing;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TestMemberNoteRepository extends JpaRepository<TestMemberNote, Long> {

    List<TestMemberNote> findByStatusOrderByIdAsc(PublishStatus status);

    /** 엔티티를 거치지 않는 투영. 가드가 투영도 막는지 본다. */
    @Query("select n.title from TestMemberNote n where n.status = dev.isaacwell.kasl.publishing.PublishStatus.PUBLISHED")
    List<String> findPublishedTitles();

    /** JPA로 보내는 네이티브 SQL. */
    @Query(value = "SELECT count(*) FROM test_member_note", nativeQuery = true)
    long countNative();
}
