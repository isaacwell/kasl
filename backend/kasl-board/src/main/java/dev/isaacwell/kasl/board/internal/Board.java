package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.BatchSize;
import org.jspecify.annotations.Nullable;

/**
 * 게시판 하나: 설명과 분류, 글이 매달리는 자리. 게시판이 무엇무엇인지와 이름·순서는 사이트 설정({@code DeclaredBoards})이 정하고, 앱이 시작할 때 설정에 있는 게시판의 행이 없으면
 * 만든다({@code docs/recipes/modules.md} "기본 게시판").
 *
 * <p>
 * 주소 이름({@code slug})은 공개 화면의 주소({@code /boards/<slug>})에 들어가고 설정과 행을 잇는다. 분류는 게시판에 딸려 있어 게시판과 함께 저장되고 지워진다.
 */
@Entity
@Table(schema = "kasl", name = "board")
public class Board extends BaseEntity {

    @Column(nullable = false)
    private String slug;

    @Column(nullable = false)
    private String description;

    @OneToMany(mappedBy = "board", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder ASC, id ASC")
    private List<BoardCategory> categories = new ArrayList<>();

    /** 기본 언어가 아닌 언어의 설명(언어 표기 → 설명). */
    @ElementCollection
    @CollectionTable(schema = "kasl", name = "board_description", joinColumns = @JoinColumn(name = "board_id"))
    @MapKeyColumn(name = "locale")
    @Column(name = "description", nullable = false)
    @BatchSize(size = 50)
    private Map<String, String> descriptions = new HashMap<>();

    /** JPA용. */
    protected Board() {
        this.slug = "";
        this.description = "";
    }

    public String getSlug() {
        return slug;
    }

    public String getDescription() {
        return description;
    }

    /**
     * 분류 목록(순서대로). 돌려준 목록은 고칠 수 없다.
     */
    public List<BoardCategory> getCategories() {
        return categories.stream()
                .sorted(Comparator.comparingInt(BoardCategory::getSortOrder))
                .toList();
    }

    /**
     * 기본 언어의 설명을 바꾼다.
     */
    public void changeDescription(String newDescription) {
        this.description = newDescription;
    }

    /**
     * 기본 언어가 아닌 언어의 설명(언어 표기 → 설명). 돌려준 지도는 고칠 수 없다.
     */
    public Map<String, String> getDescriptions() {
        return Collections.unmodifiableMap(descriptions);
    }

    /**
     * 그 언어의 설명. 없으면 {@code null}이다(기본 언어의 설명으로 보인다).
     */
    public @Nullable String descriptionIn(String locale) {
        return descriptions.get(locale);
    }

    /**
     * 다른 언어의 설명을 통째로 맞춘다. 새 지도에 없는 언어는 지운다.
     */
    public void replaceDescriptions(Map<String, String> next) {
        descriptions.keySet()
                .retainAll(next.keySet());
        for (Map.Entry<String, String> entry : next.entrySet()) {
            if (!entry.getValue()
                    .equals(descriptions.get(entry.getKey()))) {
                descriptions.put(entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * 분류 목록을 통째로 맞춘다. 새 목록에 없는 분류는 지워지고(그 분류의 글은 분류 없음이 된다), 새 분류는 더해진다.
     *
     * @param next
     *            새 목록. 이미 있던 분류는 같은 객체여야 한다
     */
    public void replaceCategories(List<BoardCategory> next) {
        categories.removeIf(category -> !next.contains(category));
        for (BoardCategory category : next) {
            if (!categories.contains(category)) {
                categories.add(category);
            }
        }
    }
}
