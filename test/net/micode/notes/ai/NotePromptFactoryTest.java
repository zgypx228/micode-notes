package net.micode.notes.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * {@link NotePromptFactory} 与 {@link NoteAiService} 单元测试（维护项 M1）。
 *
 * <p>重点验证三件事：
 * <ol>
 *   <li>长正文必须被截断到 {@link LlmConfig#MAX_CONTENT_CHARS}，控制 token 成本；</li>
 *   <li>服务层通过注入的假 Transport 可完整覆盖成功/失败路径，<b>无需联网</b>；</li>
 *   <li>LRU 缓存命中时不再发起请求，失效后重新请求。</li>
 * </ol>
 *
 * @author lisi
 */
public class NotePromptFactoryTest {

    @Test
    public void build_shouldTruncateLongContent() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LlmConfig.MAX_CONTENT_CHARS + 200; i++) {
            sb.append('字');
        }
        NotePromptFactory.Prompt prompt = NotePromptFactory.build(sb.toString());
        assertTrue(prompt.isTruncated());
        assertEquals(LlmConfig.MAX_CONTENT_CHARS, prompt.getUser().length());
    }

    @Test
    public void build_shouldNotTruncateShortContent() {
        NotePromptFactory.Prompt prompt = NotePromptFactory.build("短正文");
        assertFalse(prompt.isTruncated());
        assertEquals("短正文", prompt.getUser());
    }

    @Test
    public void build_onNull_shouldUsePlaceholder() {
        NotePromptFactory.Prompt prompt = NotePromptFactory.build(null);
        assertEquals("（正文为空）", prompt.getUser());
        assertFalse(prompt.isTruncated());
    }

    @Test
    public void build_shouldNormalizeCrLf() {
        NotePromptFactory.Prompt prompt = NotePromptFactory.build("第一行\r\n第二行\r第三行");
        assertEquals("第一行\n第二行\n第三行", prompt.getUser());
    }

    @Test
    public void systemPrompt_shouldDeclareOutputContract() {
        String sys = NotePromptFactory.getSystemPrompt();
        assertTrue(sys.contains("摘要："));
        assertTrue(sys.contains("标签："));
    }

    // ---------- 服务编排 ----------

    /** 假传输实现：可配置返回体、统计调用次数、模拟异常。 */
    private static class FakeTransport implements LlmTransport {
        int calls;
        String reply;
        LlmException failure;

        FakeTransport(String reply) {
            this.reply = reply;
        }

        @Override
        public String post(String url, String jsonBody, String apiKey, int timeoutMs)
                throws LlmException {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return reply;
        }
    }

    private static String okBody(String content) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":"
                + LlmRequestBuilder.quote(content) + "}}]}";
    }

    private static LlmConfig validConfig() {
        LlmConfig c = new LlmConfig();
        c.setApiKey("sk-test");
        return c;
    }

    @Test
    public void summarize_shouldReturnParsedResult() throws Exception {
        FakeTransport t = new FakeTransport(okBody("摘要：买牛奶\n标签：生活；购物"));
        NoteAiService service = new NoteAiService(validConfig(), t);

        AiResult r = service.summarize(1L, "记得买牛奶和鸡蛋");

        assertEquals("买牛奶", r.getSummary());
        assertEquals(2, r.getTags().size());
        assertEquals(1, t.calls);
    }

    @Test
    public void summarize_shouldHitCacheOnSecondCall() throws Exception {
        FakeTransport t = new FakeTransport(okBody("摘要：x\n标签：a"));
        NoteAiService service = new NoteAiService(validConfig(), t);

        service.summarize(7L, "正文");
        service.summarize(7L, "正文");

        assertEquals("第二次应命中缓存，不再发起请求", 1, t.calls);
    }

    @Test
    public void invalidate_shouldForceRefetch() throws Exception {
        FakeTransport t = new FakeTransport(okBody("摘要：x\n标签：a"));
        NoteAiService service = new NoteAiService(validConfig(), t);

        service.summarize(7L, "正文");
        service.invalidate(7L);
        service.summarize(7L, "正文");

        assertEquals(2, t.calls);
    }

    @Test
    public void summarize_withoutApiKey_shouldThrowConfigError() {
        LlmConfig config = new LlmConfig();
        config.setApiKey("");
        NoteAiService service = new NoteAiService(config, new FakeTransport("{}"));
        try {
            service.summarize(1L, "正文");
            org.junit.Assert.fail("应当抛出 CONFIG 异常");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.CONFIG, e.getKind());
        }
    }

    @Test
    public void summarize_shouldPropagateNetworkError() {
        FakeTransport t = new FakeTransport(null);
        t.failure = new LlmException(LlmException.Kind.NETWORK, "超时");
        NoteAiService service = new NoteAiService(validConfig(), t);
        try {
            service.summarize(1L, "正文");
            org.junit.Assert.fail("应当抛出 NETWORK 异常");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.NETWORK, e.getKind());
        }
    }

    @Test
    public void summarize_onUnparsableOutput_shouldThrowParseError() {
        FakeTransport t = new FakeTransport(okBody("   "));
        NoteAiService service = new NoteAiService(validConfig(), t);
        try {
            service.summarize(1L, "正文");
            org.junit.Assert.fail("应当抛出 PARSE 异常");
        } catch (LlmException e) {
            assertEquals(LlmException.Kind.PARSE, e.getKind());
        }
    }

    @Test
    public void cache_shouldEvictBeyondCapacity() throws Exception {
        FakeTransport t = new FakeTransport(okBody("摘要：x\n标签：a"));
        NoteAiService service = new NoteAiService(validConfig(), t);
        for (long i = 0; i < 40; i++) {
            service.summarize(i, "正文");
        }
        assertTrue("缓存容量应被限制", service.cachedCount() <= 32);
    }

    @Test
    public void config_shouldClampValues() {
        LlmConfig c = new LlmConfig();
        c.setMaxTokens(99999);
        assertEquals(4096, c.getMaxTokens());
        c.setMaxTokens(1);
        assertEquals(64, c.getMaxTokens());
        c.setTimeoutMs(10);
        assertEquals(1000, c.getTimeoutMs());
    }
}
