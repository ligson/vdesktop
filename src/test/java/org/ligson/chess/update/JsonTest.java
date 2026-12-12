package org.ligson.chess.update;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 迷你 JSON 解析器：标量、嵌套、转义、报错。 */
class JsonTest {

    @Test
    void scalars() {
        Map<String, Object> m = Json.asObject(Json.parse("""
                {"s": "hi", "i": 42, "neg": -7, "f": 1.5, "e": 2e3,
                 "t": true, "fa": false, "n": null}
                """));
        assertEquals("hi", m.get("s"));
        assertEquals(42L, m.get("i"));
        assertEquals(-7L, m.get("neg"));
        assertEquals(1.5, (Double) m.get("f"), 1e-9);
        assertEquals(2000.0, (Double) m.get("e"), 1e-9);
        assertEquals(Boolean.TRUE, m.get("t"));
        assertEquals(Boolean.FALSE, m.get("fa"));
        assertNull(m.get("n"));
        assertTrue(m.get("n") == null);
    }

    @Test
    void nestingAndArrays() {
        Map<String, Object> m = Json.asObject(Json.parse("""
                {"assets": [
                   {"name": "a.dmg", "size": 100},
                   {"name": "b.exe", "size": 200, "tags": [1, 2]}
                ], "empty": [], "obj": {}}
                """));
        List<?> assets = (List<?>) m.get("assets");
        assertEquals(2, assets.size());
        assertEquals("a.dmg", Json.asObject(assets.get(0)).get("name"));
        assertEquals(200L, Json.asObject(assets.get(1)).get("size"));
        assertEquals(List.of(1L, 2L), assets.get(1) instanceof Map<?, ?> am
                ? am.get("tags") : null);
        assertEquals(List.of(), m.get("empty"));
        assertEquals(Map.of(), m.get("obj"));
    }

    @Test
    void stringEscapes() {
        // text block 里 \\n 等先被 Java 解一层，解析器看到的是标准 JSON 转义
        Map<String, Object> m = Json.asObject(Json.parse("""
                {"s": "a\\"b\\\\c\\/d\\n\\t\\r\\b\\f中"}
                """));
        assertEquals("a\"b\\c/d\n\t\r\b\f中", m.get("s"));
    }

    @Test
    void unicodeEscape() {
        // 用普通字符串不用 text block：uXXXX 转义在 text block 里会被编译器先吃掉
        // （注释里写反斜杠 u 也一样中招——Unicode 预处理发生在 lex 之前）
        Map<String, Object> m = Json.asObject(Json.parse("{\"s\": \"\\u4e2d\\u6587\"}"));
        assertEquals("中文", m.get("s"));
    }

    @Test
    void whitespaceTolerated() {
        assertEquals(Map.of("a", 1L),
                Json.asObject(Json.parse("  {\n  \"a\" : 1\n}  ")));
    }

    @Test
    void errors() {
        assertThrows(IllegalStateException.class, () -> Json.parse("{\"a\":1} trailing"));
        assertThrows(IllegalStateException.class, () -> Json.parse("{\"a\":1"));
        assertThrows(IllegalStateException.class, () -> Json.parse("[1,2"));
        assertThrows(IllegalStateException.class, () -> Json.parse("{\"a\" 1}"));
        assertThrows(IllegalStateException.class, () -> Json.parse("[1 2]"));
        assertThrows(IllegalStateException.class, () -> Json.parse("[tru]"));
    }

    @Test
    void asObjectRejectsNonObject() {
        assertThrows(IllegalStateException.class, () -> Json.asObject(Json.parse("[1]")));
    }
}