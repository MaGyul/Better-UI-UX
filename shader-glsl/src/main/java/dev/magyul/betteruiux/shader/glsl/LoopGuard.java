package dev.magyul.betteruiux.shader.glsl;

import io.github.douira.glsl_transformer.ast.node.statement.CompoundStatement;
import io.github.douira.glsl_transformer.ast.node.statement.Statement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.DoWhileLoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.ForLoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.LoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.WhileLoopStatement;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

import java.util.ArrayList;
import java.util.List;

/**
 * 셰이더 안전(docs/shader-plan.md S4) 시제품: 모든 {@code for}·{@code while}·{@code do} 반복 몸체 앞에 {@code if (++_uiuxIter > uIterMax) break;} 를 넣는다.
 * {@code _uiuxIter}·{@code uIterMax} 는 모드가 셰이더 앞에 선언한다. GLSL 에는 재귀·goto 가 없으므로 이것으로 모든 셰이더가 끝난다.
 */
public final class LoopGuard {
    private LoopGuard() {}

    static final String GUARD = "if (++_uiuxIter > uIterMax) break;";

    /** 소스의 모든 반복에 상한 줄을 넣은 GLSL. 읽지 못하면 {@link io.github.douira.glsl_transformer.ast.transform.TransformationException} 등. */
    public static String guard(String source) {
        SingleASTTransformer<?> t = new SingleASTTransformer<>();
        t.setTransformation((tu, root) -> insertAll(t, root));
        return t.transform(source);
    }

    /** 이 AST 의 모든 반복. */
    static List<LoopStatement> loops(Root root) {
        List<LoopStatement> loops = new ArrayList<>();
        loops.addAll(root.nodeIndex.get(ForLoopStatement.class));
        loops.addAll(root.nodeIndex.get(WhileLoopStatement.class));
        loops.addAll(root.nodeIndex.get(DoWhileLoopStatement.class));
        return loops;
    }

    /** 이 AST 의 모든 반복에 상한 줄을 넣는다. 넣은 수. */
    static int insertAll(SingleASTTransformer<?> t, Root root) {
        List<LoopStatement> loops = loops(root);
        for (LoopStatement loop : loops) insert(t, root, loop);
        return loops.size();
    }

    private static void insert(SingleASTTransformer<?> t, Root root, LoopStatement loop) {
        Statement guard = t.parseStatement(root, GUARD);
        Statement body = loop.getStatement();
        if (body instanceof CompoundStatement block) {
            block.getStatements().add(0, guard);
            return;
        }
        CompoundStatement block = (CompoundStatement) t.parseStatement(root, "{ " + GUARD + " }");   // 중괄호 없는 몸체: { 상한; 원래 몸체 }(루트에 등록된 블록)
        body.replaceBy(block);
        block.getStatements().add(body);
    }
}
