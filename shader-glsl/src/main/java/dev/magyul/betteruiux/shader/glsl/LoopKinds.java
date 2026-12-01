package dev.magyul.betteruiux.shader.glsl;

import io.github.douira.glsl_transformer.ast.node.abstract_node.ASTNode;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.Expression;
import io.github.douira.glsl_transformer.ast.node.expression.LiteralExpression;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.AdditionAssignmentExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.BinaryExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.GreaterThanEqualExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.GreaterThanExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.LessThanEqualExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.LessThanExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.SubtractionAssignmentExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.DecrementPostfixExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.DecrementPrefixExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.IncrementPostfixExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.IncrementPrefixExpression;
import io.github.douira.glsl_transformer.ast.node.statement.loop.ConditionLoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.ForLoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.loop.LoopStatement;
import io.github.douira.glsl_transformer.ast.node.statement.selection.SwitchStatement;
import io.github.douira.glsl_transformer.ast.node.statement.terminal.BreakStatement;
import io.github.douira.glsl_transformer.ast.node.statement.terminal.DiscardStatement;
import io.github.douira.glsl_transformer.ast.node.statement.terminal.ReturnStatement;
import io.github.douira.glsl_transformer.ast.node.type.initializer.ExpressionInitializer;
import io.github.douira.glsl_transformer.ast.query.Root;

/**
 * 반복 분류(docs/shader-plan.md S4). 상한 줄을 넣기 <b>전</b>에 본다(상한 줄 자체가 break 다).
 * <ul>
 *   <li>{@link Kind#INFINITE}: 조건이 없거나 {@code true} 이고, 이 반복을 벗어나는 {@code break}·{@code return}·{@code discard} 가 없다.</li>
 *   <li>{@link Kind#PROVEN}: {@code for (int i = 상수; i < 상수; i++)} 꼴(비교·증감 방향이 맞고, 몸체가 {@code i} 를 바꾸거나 함수 인자로 넘기지 않는다).</li>
 *   <li>{@link Kind#UNPROVEN}: 그 밖. 상한으로만 멈춘다.</li>
 * </ul>
 */
final class LoopKinds {
    private LoopKinds() {}

    enum Kind { PROVEN, UNPROVEN, INFINITE }

    static Kind classify(Root root, LoopStatement loop) {
        Expression cond = loop instanceof ForLoopStatement f ? f.getCondition() : loop instanceof ConditionLoopStatement c ? c.getCondition() : null;
        boolean alwaysTrue = cond == null || cond instanceof LiteralExpression l && l.isBoolean() && l.getBoolean();
        if (alwaysTrue && !exits(root, loop)) return Kind.INFINITE;
        if (loop instanceof ForLoopStatement f && provenFor(root, f)) return Kind.PROVEN;
        return Kind.UNPROVEN;
    }

    /** 이 반복을 벗어나는 길이 몸체에 있는가: return·discard 는 어디에 있어도, break 는 가장 가까운 반복·switch 가 이 반복일 때만. */
    private static boolean exits(Root root, LoopStatement loop) {
        for (ReturnStatement r : root.nodeIndex.get(ReturnStatement.class)) if (r.hasAncestor(loop)) return true;
        for (DiscardStatement d : root.nodeIndex.get(DiscardStatement.class)) if (d.hasAncestor(loop)) return true;
        for (BreakStatement b : root.nodeIndex.get(BreakStatement.class)) {
            ASTNode owner = b.getAncestor(n -> n instanceof LoopStatement || n instanceof SwitchStatement);
            if (owner == loop) return true;
        }
        return false;
    }

    private static boolean provenFor(Root root, ForLoopStatement f) {
        String name = null;
        if (f.getInitDeclaration() instanceof TypeAndInitDeclaration d && d.getMembers().size() == 1) {
            DeclarationMember m = d.getMembers().get(0);
            if (m.getInitializer() instanceof ExpressionInitializer ei && number(ei.getExpression()) != null) name = m.getName().getName();
        }
        if (name == null) return false;
        // 조건: i < N, i <= N, i > N, i >= N (N 은 숫자 글자)
        int dirNeeded;
        Expression cond = f.getCondition();
        if (!(cond instanceof BinaryExpression bin) || !isRef(bin.getLeft(), name) || number(bin.getRight()) == null) return false;
        if (cond instanceof LessThanExpression || cond instanceof LessThanEqualExpression) dirNeeded = 1;
        else if (cond instanceof GreaterThanExpression || cond instanceof GreaterThanEqualExpression) dirNeeded = -1;
        else return false;
        // 증감: i++, ++i, i--, --i, i += 양수, i -= 양수
        Expression inc = f.getIncrementer();
        int dir;
        if (inc instanceof IncrementPostfixExpression u && isRef(u.getOperand(), name) || inc instanceof IncrementPrefixExpression v && isRef(v.getOperand(), name)) dir = 1;
        else if (inc instanceof DecrementPostfixExpression u && isRef(u.getOperand(), name) || inc instanceof DecrementPrefixExpression v && isRef(v.getOperand(), name)) dir = -1;
        else if (inc instanceof AdditionAssignmentExpression a && isRef(a.getLeft(), name) && positive(a.getRight())) dir = 1;
        else if (inc instanceof SubtractionAssignmentExpression s && isRef(s.getLeft(), name) && positive(s.getRight())) dir = -1;
        else return false;
        if (dir != dirNeeded) return false;
        // 몸체가 i 를 바꾸지 않는다: 대입·증감의 대상이거나 함수 인자(out/inout 일 수 있다)이면 증명하지 않는다
        for (ReferenceExpression r : root.nodeIndex.get(ReferenceExpression.class)) {
            if (!r.getIdentifier().getName().equals(name) || !r.hasAncestor(f.getStatement()) && r.getParent() != f.getStatement()) continue;
            ASTNode p = r.getParent();
            if (p instanceof BinaryExpression b && b.getLeft() == r && b.getClass().getSimpleName().endsWith("AssignmentExpression")) return false;
            if (p instanceof IncrementPostfixExpression || p instanceof IncrementPrefixExpression || p instanceof DecrementPostfixExpression || p instanceof DecrementPrefixExpression) return false;
            if (p instanceof FunctionCallExpression) return false;
        }
        return true;
    }

    private static boolean isRef(Expression e, String name) { return e instanceof ReferenceExpression r && r.getIdentifier().getName().equals(name); }

    private static Double number(Expression e) {
        if (e instanceof LiteralExpression l && (l.isInteger() || l.isFloatingPoint())) return l.isInteger() ? (double) l.getInteger() : l.getFloating();
        return null;
    }

    private static boolean positive(Expression e) {
        Double n = number(e);
        return n != null && n > 0;
    }
}
