package dev.magyul.betteruiux.shader.glsl;

import dev.magyul.betteruiux.core.shader.ShaderChecker;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link ShaderChecker} 구현(애드온, AGPL-3.0): glsl-transformer 로 제작자 코드를 AST 로 읽어 반복 상한을 넣고({@link LoopGuard}),
 * {@code uniform} 선언을 지워 목록으로 돌려준다. 출력은 다시 찍은 코드라 줄이 바뀐다(2.0.2 는 {@code #line} 을 내지 않았다, 2026-12-01 확인):
 * 문법 오류의 제작자 줄은 본 모드가 원본을 먼저 컴파일해 알린다.
 */
public final class GlslShaderChecker implements ShaderChecker {
    @Override
    public Result check(String source) {
        List<Uniform> uniforms = new ArrayList<>();
        int[] loops = {0, 0};
        List<String> problems = new ArrayList<>();
        try {
            SingleASTTransformer<?> t = new SingleASTTransformer<>();
            t.setPrintType(PrintType.INDENTED);
            t.setTransformation((tu, root) -> {
                for (var loop : LoopGuard.loops(root)) {                    // 상한 줄(그 자체가 break)을 넣기 전에 나눈다
                    switch (LoopKinds.classify(root, loop)) {
                        case INFINITE -> problems.add("a " + kindName(loop) + " loop never ends (its condition is always true and nothing breaks or returns out of it)");
                        case UNPROVEN -> loops[1]++;
                        case PROVEN -> { }
                    }
                }
                loops[0] = LoopGuard.insertAll(t, root);
                List<DeclarationExternalDeclaration> drop = new ArrayList<>();
                for (var child : tu.getChildren()) {                       // 선언 순서대로(색인은 순서를 지키지 않는다): 인자가 이 순서로 들어간다(S3)
                    if (!(child instanceof DeclarationExternalDeclaration ext) || !(ext.getDeclaration() instanceof TypeAndInitDeclaration d) || !isUniform(d)) continue;
                    String type = ASTPrinter.print(PrintType.COMPACT, d.getType().getTypeSpecifier()).trim();
                    for (DeclarationMember m : d.getMembers()) {
                        String init = m.getInitializer() == null ? null : ASTPrinter.print(PrintType.COMPACT, m.getInitializer()).trim();
                        uniforms.add(new Uniform(m.getName().getName(), type, init));
                    }
                    drop.add(ext);
                }
                for (DeclarationExternalDeclaration ext : drop) ext.detachAndDelete();
            });
            String out = t.transform(source);
            if (!problems.isEmpty()) return new Result(null, uniforms, problems, loops[0], loops[1]);
            return new Result(out, uniforms, List.of(), loops[0], loops[1]);
        } catch (RuntimeException e) {
            String msg = e.getMessage();
            return new Result(null, List.of(), List.of(msg == null ? e.toString() : msg), 0, 0);
        }
    }

    private static String kindName(Object loop) {
        String n = loop.getClass().getSimpleName();
        return n.startsWith("For") ? "for" : n.startsWith("DoWhile") ? "do-while" : "while";
    }

    private static boolean isUniform(TypeAndInitDeclaration d) {
        var q = d.getType().getTypeQualifier();
        if (q == null) return false;
        for (var part : q.getParts()) if (part instanceof StorageQualifier s && s.storageType == StorageQualifier.StorageType.UNIFORM) return true;
        return false;
    }
}
