/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.ai;

import java.util.Collections;
import java.util.List;

/**
 * AI 处理结果：一句话摘要 + 若干标签（维护项 M1）。
 *
 * <p>不可变值对象。选择不可变是为了让缓存（{@link NoteAiService}）可以安全地
 * 被多个界面线程共享，无需额外同步。
 *
 * @author lisi
 */
public final class AiResult {

    /** 摘要文本，可能为空串（模型只返回了标签时）。 */
    private final String summary;

    /** 标签列表，已去重、去空白、大小写保持原样。 */
    private final List<String> tags;

    public AiResult(String summary, List<String> tags) {
        this.summary = summary == null ? "" : summary;
        this.tags = tags == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(tags);
    }

    public String getSummary() {
        return summary;
    }

    public List<String> getTags() {
        return tags;
    }

    /** 是否没有任何可用内容（用于判定"解析失败"）。 */
    public boolean isEmpty() {
        return summary.length() == 0 && tags.isEmpty();
    }

    @Override
    public String toString() {
        return "AiResult{summary='" + summary + "', tags=" + tags + '}';
    }
}
