package dev.isaacwell.kasl.ai.internal;

import com.networknt.schema.Schema;
import dev.isaacwell.kasl.ai.AiTool;
import dev.isaacwell.kasl.ai.AiToolAudience;
import dev.isaacwell.kasl.ai.AiToolRisk;
import dev.isaacwell.kasl.ai.AiToolSpec;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 등록된 도구({@link AiTool} 빈) 전부. 시작할 때 규칙을 검사한다: 이름이 겹치지 않고, 입력 스키마가 객체 스키마이며, <b>방문자 도구는 조회뿐</b>이다.
 */
public final class AiToolRegistry {

    private final Map<String, AiTool> byName = new LinkedHashMap<>();

    private final Map<String, Schema> schemas = new HashMap<>();

    /**
     * 만든다.
     *
     * @throws IllegalStateException
     *             규칙을 어긴 도구가 있을 때(앱이 시작하지 않는다)
     */
    public AiToolRegistry(List<AiTool> tools) {
        for (AiTool tool : tools) {
            if (!tool.name()
                    .matches("[a-z][a-z0-9_]{0,63}")) {
                throw new IllegalStateException("AI 도구 이름이 잘못됐습니다: " + tool.name());
            }
            if (byName.put(tool.name(), tool) != null) {
                throw new IllegalStateException("같은 이름의 AI 도구가 두 번 등록됐습니다: " + tool.name());
            }
            if (tool.permission()
                    .editTarget()) {
                throw new IllegalStateException("AI 도구에는 편집 화면의 권한(AiTaskPermission.editing)을 사용하지 않습니다: " + tool
                        .name());
            }
            if (tool.audience() == AiToolAudience.VISITOR && tool.risk() != AiToolRisk.READ) {
                throw new IllegalStateException("방문자 AI의 도구는 조회만 할 수 있습니다: " + tool.name());
            }
            try {
                schemas.put(tool.name(), AiSchemas.load(tool.inputSchema()));
            } catch (RuntimeException e) {
                throw new IllegalStateException("AI 도구의 입력 스키마가 잘못됐습니다: " + tool.name(), e);
            }
        }
    }

    /** 등록된 도구 전부(등록한 순서). */
    public List<AiTool> all() {
        return List.copyOf(byName.values());
    }

    /** 이름으로 찾는다. */
    public @Nullable AiTool find(String name, AiToolAudience audience) {
        AiTool tool = byName.get(name);
        return tool != null && tool.audience() == audience ? tool : null;
    }

    /** 그 관리자의 챗봇에 보일 도구(권한이 맞는 것). 이름순. */
    public List<AiTool> forAdmin(AdminPrincipal admin) {
        List<AiTool> visible = new ArrayList<>();
        for (AiTool tool : byName.values()) {
            if (tool.audience() == AiToolAudience.ADMIN && tool.permission()
                    .allows(admin)) {
                visible.add(tool);
            }
        }
        visible.sort((left, right) -> left.name()
                .compareTo(right.name()));
        return visible;
    }

    /** 방문자 AI의 도구. 이름순. */
    public List<AiTool> forVisitor() {
        List<AiTool> visible = new ArrayList<>();
        for (AiTool tool : byName.values()) {
            if (tool.audience() == AiToolAudience.VISITOR) {
                visible.add(tool);
            }
        }
        visible.sort((left, right) -> left.name()
                .compareTo(right.name()));
        return visible;
    }

    /** 모델에게 주는 정의. */
    public static List<AiToolSpec> specs(List<AiTool> tools) {
        List<AiToolSpec> specs = new ArrayList<>();
        for (AiTool tool : tools) {
            specs.add(new AiToolSpec(tool.name(), tool.description(), tool.inputSchema()));
        }
        return specs;
    }

    /** 인자가 입력 스키마에 맞는지. */
    public boolean valid(AiTool tool, String argumentsJson) {
        Schema schema = schemas.get(tool.name());
        return schema == null || AiSchemas.violation(schema, argumentsJson)
                .isEmpty();
    }
}
