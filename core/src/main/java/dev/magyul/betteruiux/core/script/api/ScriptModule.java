package dev.magyul.betteruiux.core.script.api;

import java.util.List;

/**
 * 스크립트가 {@code require('이름공간:이름')} 으로 불러 쓰는 내장 모듈(예: {@code uiux:player}).
 * 모듈은 전역에 미리 깔리지 않는다: 문서가 처음 {@code require} 할 때 {@link #open} 으로 그 문서 전용 세션을 만들고, 문서가 닫히면 세션을 닫는다.
 *
 * <p>경계를 넘는 값(인자, 반환값, 이벤트 내용)은 null, Boolean, Number, String, 그리고 그것들로 만든 Map/List 뿐이다.
 * 오래 사는 객체(핑, 컨테이너 등)는 {@link ModuleContext#handle} 의 정수 id 로 주고받는다.
 *
 * <p>등록은 {@link ScriptModules#register}. {@code uiux:} 이름공간은 Better UI/UX 가 쓴다. 다른 모드는 자기 모드 id 를 쓴다.
 */
public interface ScriptModule {
    /** 모듈 이름 {@code 이름공간:이름}(소문자, 숫자, {@code _ . - /}). 예: {@code uiux:player}. */
    String name();

    /** 모듈 전체의 등급. 서버가 연 화면은 {@link Access#READ} 모듈만 불러올 수 있다. */
    Access access();

    /** 함수 하나의 등급(기본은 모듈 등급). READ 모듈 안의 일부 함수만 막을 때 {@link Access#WRITE} 를 돌려준다. */
    default Access access(String function) { return access(); }

    /** 스크립트가 부를 수 있는 함수 이름들. 목록에 없는 이름은 호출되지 않는다. */
    List<String> functions();

    /**
     * 스크립트 쪽 래퍼 소스(선택). CommonJS 모듈 본문처럼 쓰며 {@code exports, require, module, host} 를 받는다.
     * {@code host.call(fn, ...args)} 로 이 모듈의 함수를 부르고, {@code host.on/off/once} 등은 {@link ModuleContext#emit} 이벤트를 받는다.
     * null 이면 {@link #functions()} 마다 같은 이름의 함수와 이벤트 메서드를 가진 객체가 자동으로 만들어진다.
     */
    default String wrapper() { return null; }

    /**
     * 편집기용 TypeScript 타입 정의(선택): {@code declare module "이름" { … }} 의 본문({@code export function f(x: number): string;} 등).
     * 기본은 모듈 클래스와 같은 jar 의 리소스 {@code /assets/<이름공간>/types/modules/<이름>.d.ts}({@code /} 는 {@code _}). 없으면 null 이고,
     * 그러면 {@link #functions()} 이름으로 any 타입이 만들어진다(docs/editor-code-plan.md C1).
     */
    default String typings() {
        String n = name();
        int c = n == null ? -1 : n.indexOf(':');
        if (c <= 0) return null;
        String ns = n.substring(0, c);
        if (ns.equals("uiux")) ns = "better_uiux";                 // uiux: 이름공간은 Better UI/UX(모드 id better_uiux)의 것
        String res = "/assets/" + ns + "/types/modules/" + n.substring(c + 1).replace('/', '_') + ".d.ts";
        try (java.io.InputStream in = getClass().getResourceAsStream(res)) {
            return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** 문서 하나를 위한 세션을 연다(그 문서가 처음 require 할 때 한 번, 스크립트 스레드에서). */
    Session open(ModuleContext ctx);

    /** 문서 하나에 붙은 모듈 상태. 메서드는 모두 스크립트 스레드에서 불린다({@link #close} 는 다른 스레드일 수 있다). */
    interface Session extends AutoCloseable {
        /**
         * 함수 하나를 실행한다. 잘못된 인자는 {@link IllegalArgumentException}(스크립트에는 TypeError),
         * 스크립트에 이름을 보여 줄 오류는 {@link dev.magyul.betteruiux.core.script.ScriptDom.DomError} 로 던진다.
         */
        Object call(String function, List<Object> args);

        /** 문서가 닫힐 때. 구독, 리스너, 핸들을 정리한다. */
        @Override
        default void close() { }
    }

    /** 모듈과 함수의 등급. */
    enum Access {
        /** 읽기와 무해한 동작(UI 소리, 화면 안 이동). 서버가 연 화면에서도 쓸 수 있다. */
        READ,
        /** 게임 상태를 바꾸거나 밖으로 나가는 동작(설정 저장, 접속, 채팅/명령 보내기). 로컬 팩에서만 쓸 수 있다. */
        WRITE
    }
}
