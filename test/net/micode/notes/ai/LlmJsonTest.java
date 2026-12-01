package net.micode.notes.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

/**
 * {@link LlmRequestBuilder} 与 {@link LlmResponseParser} 单元测试（维护项 M1）。
 *
 * <p>JSON 转义是"用户输入直达协议层"的典型风险点：少转义一个字符，
 * 服务端就收到残破 JSON 返回 400，而这类 bug 在真机上极难复现
 * （取决于用户恰好输入了什么）。故在此做穷举式覆盖。
 *
 * @author lisi
 */
public class LlmJsonTest {

    // ---------- 请求体转义 ----------

    @Test
    public void quote_shouldEscapeDoubleQuote() {
        assertEquals("\"a\\\"b\"", LlmRequestBuilder.quote("a\"b"));
    }

    @Test
    public void quote_shouldEscapeBackslash() {
        assertEquals("\"C:\\\\tmp\"", LlmRequestBuilder.quote("C:\\tmp"));
    }

    @Test
    public void quote_shouldEscapeWhitespaceControls() {
        assertEquals("\"a\\nb\\rc\\td\"", LlmRequestBuilder.quote("a\nb\rc\td"));
    }

    @Test
    public void quote_shouldEscapeLowControlCharsAsUnicode() {
        assertEquals("\"\\u0001\\u001f\"", LlmRequestBuilder.quote("\u0001\u001f"));
    }

    @Test
    public void quote_shouldKeepChineseUntouched() {
        assertEquals("\"明天开会\"", LlmRequestBuilder.quote("明天开会"));
    }

    @Test
    public void quote_onNull_shouldReturnEmptyPair() {
        assertEquals("\"\"", LlmRequestBuilder.quote(null));
    }

    @Test
    public void buildChatRequest_shouldContainBothRolesAndModel() {
        String body = LlmRequestBuilder.buildChatRequest("gpt-4o-mini", "系统指令", "用户内容", 512);
        assertTrue(body.contains("\"model\":\"gpt-4o-mini\""));
        assertTrue(body.contains("\"role\":\"system\""));
        assertTrue(body.contains("\"role\":\"user\""));
        assertTrue(body.contains("\"max_tokens\":512"));
        assertTrue(body.startsWith("{") && body.endsWith("}"));
    }

    @Test
    public void buildChatRequest_shouldBeParseableByJson() throws Exception {
        String body = LlmRequestBuilder.buildChatRequest("m", "含\"引号\"的指令", "含\n换行的正文", 128);
        // 用 org.json 反序列化，验证转义后仍是合法 JSON
        org.json.JSONObject obj = new org.json.JSONObject(body);
        org.json.JSONArray messages = obj.getJSONArray("messages");
        assertEquals(2, messages.length());
        assertEquals("含\"引号\"的指令", messages.getJSONObject(0).getString("content"));
        assertEquals("含\n换行的正文", messages.getJSONObject(1).getString("content"));
    }

    // ---------- 响应解析 ----------

    @Test
    public void extractContent_shouldReadFirstChoice() throws Exception {
        String body = "{\"choices\":[{\"message\":{\"role\":\"assistant\","
                + "\"content\":\"摘要：x\\n标签：a\"}}]}";
        assertEquals("摘要：x\n标签：a", LlmResponseParser.extractContent(body));
    }

    @Test
    public void extractContent_onErrorObject_shouldThrowHttpKind() {
        try {
            LlmResponseParser.extractContent("{\"error\":{\"message\":\"invalid api key\"}}");
            fail("应当抛出 LlmException");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.HTTP, e.getKind());
            assertTrue(e.getMessage().contains("invalid api key"));
        }
    }

    @Test
    public void extractContent_onEmptyChoices_shouldThrowParseKind() {
        try {
            LlmResponseParser.extractContent("{\"choices\":[]}");
            fail("应当抛出 LlmException");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.PARSE, e.getKind());
        }
    }

    @Test
    public void extractContent_onNonJson_shouldThrowParseKind() {
        try {
            LlmResponseParser.extractContent("<html>502 Bad Gateway</html>");
            fail("应当抛出 LlmException");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.PARSE, e.getKind());
        }
    }

    @Test
    public void extractContent_onBlankBody_shouldThrowParseKind() {
        try {
            LlmResponseParser.extractContent("   ");
            fail("应当抛出 LlmException");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.PARSE, e.getKind());
        }
    }
}
