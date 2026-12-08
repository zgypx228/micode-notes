#!/usr/bin/env bash
# 编译并运行本仓库的全部单元测试（纯 JVM，无需 Android SDK / 模拟器）。
# 用法： ./run-tests.sh     或     bash run-tests.sh
set -e

cd "$(dirname "$0")"

# Windows(Git Bash) 用 ";" 分隔 classpath，类 Unix 用 ":"
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) SEP=';' ;;
  *)                    SEP=':' ;;
esac

CP="lib/junit-4.13.2.jar${SEP}lib/hamcrest-core-1.3.jar${SEP}lib/json-20240303.jar"
OUT="build/test-classes"
rm -rf "$OUT"
mkdir -p "$OUT"

# 被测类：均为不依赖 android.* 的纯 Java 实现（Service/Activity/Adapter 等
# Android 组件不在其中，它们的逻辑已被抽取到这些类里）。
SOURCES=(
  src/net/micode/notes/ai/AiResult.java
  src/net/micode/notes/ai/AiTagParser.java
  src/net/micode/notes/ai/HttpLlmTransport.java
  src/net/micode/notes/ai/LlmConfig.java
  src/net/micode/notes/ai/LlmException.java
  src/net/micode/notes/ai/LlmRequestBuilder.java
  src/net/micode/notes/ai/LlmResponseParser.java
  src/net/micode/notes/ai/LlmTransport.java
  src/net/micode/notes/ai/NoteAiService.java
  src/net/micode/notes/ai/NotePromptFactory.java
  src/net/micode/notes/markdown/MarkdownBlock.java
  src/net/micode/notes/markdown/MarkdownHtmlRenderer.java
  src/net/micode/notes/markdown/MarkdownParser.java
  src/net/micode/notes/tool/GTaskStringUtils.java
  src/net/micode/notes/tool/SearchUtils.java
  src/net/micode/notes/ui/selection/SelectionState.java
  src/net/micode/notes/voice/TranscriptMerger.java
)

javac -encoding UTF-8 -d "$OUT" -cp "$CP" "${SOURCES[@]}" $(find test -name '*.java')

TESTS=$(cd "$OUT" && find . -name '*Test.class' \
  | sed 's|^\./||; s|\.class$||; s|/|.|g' | tr '\n' ' ')

echo "test classes: $(echo $TESTS | wc -w)"
java -cp "$OUT${SEP}${CP}" org.junit.runner.JUnitCore $TESTS
