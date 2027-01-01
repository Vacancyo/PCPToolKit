/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If
 * not, see <https://www.gnu.org/licenses/>.
 *
 * @file ScriptTests.cpp
 * @brief 脚本模块测试入口。
 *
 * 该代码文件覆盖解析、运行时、视觉边界、逻辑运算和模板匹配等关键脚本功能。
 */
#include "script/Parser.h"
#include "script/Runtime.h"
#include "script/TemplateCodec.h"
#include "script/TemplateMatcher.h"
#include "script/Error.h"

#include <cmath>
#include <cstdint>
#include <fstream>
#include <iostream>
#include <string>
#include <vector>

namespace {

int failures = 0;

/**
 * @brief 检查测试条件并记录失败。
 * @param condition 测试条件。
 * @param expression 条件原文。
 * @param line 调用所在行号。
 */
void check(bool condition, const char* expression, int line) {
    if (condition) return;
    std::cerr << "line " << line << ": CHECK failed: " << expression << "\n";
    ++failures;
}

/**
 * @brief 检查浮点测试结果是否在容差范围内。
 * @param actual 实际值。
 * @param expected 期望值。
 * @param tolerance 允许误差。
 * @param line 调用所在行号。
 */
void checkNear(double actual, double expected, double tolerance, int line) {
    if (std::abs(actual - expected) <= tolerance) return;
    std::cerr << "line " << line << ": expected " << expected << ", got " << actual << "\n";
    ++failures;
}

#define CHECK(expression) check((expression), #expression, __LINE__)
#define CHECK_NEAR(actual, expected, tolerance) \
    checkNear((actual), (expected), (tolerance), __LINE__)

using pcp::script::MatchResult;
using pcp::script::NormalizedRect;

/**
 * @brief 用于脚本运行时测试的宿主实现。
 */
class FakeHost final : public pcp::script::Host {
public:
    /**
     * @brief 构造测试宿主。
     * @param result 模板匹配要返回的结果。
     */
    explicit FakeHost(MatchResult result) : testResult(result) {}

    /**
     * @brief 返回测试宿主的取消状态。
     * @return 取消状态。
     */
    bool cancelled() const override { return cancelRequested; }

    /**
     * @brief 返回测试宿主当前毫秒时间。
     * @return 当前毫秒时间。
     */
    int64_t nowMillis() const override { return currentTime; }

    /**
     * @brief 记录脚本日志。
     * @param message 日志文本。
     */
    void log(std::string_view message) override { logs.emplace_back(message); }

    /**
     * @brief 记录脚本休眠请求。
     * @param milliseconds 休眠毫秒数。
     */
    void sleep(int64_t milliseconds) override {
        sleeps.push_back(milliseconds);
        currentTime += milliseconds;
        if (cancelOnSleep) cancelRequested = true;
    }

    /**
     * @brief 记录脚本单击请求。
     * @param x 横坐标。
     * @param y 纵坐标。
     */
    void tap(double x, double y) override { taps.emplace_back(x, y); }

    /**
     * @brief 记录脚本滑动请求。
     * @param x1 起点横坐标。
     * @param y1 起点纵坐标。
     * @param x2 终点横坐标。
     * @param y2 终点纵坐标。
     * @param durationMillis 滑动持续时间，单位为毫秒。
     */
    void swipe(double x1, double y1, double x2, double y2, int64_t durationMillis) override {
        swipes.push_back(Swipe{x1, y1, x2, y2, durationMillis});
    }

    /**
     * @brief 记录模板匹配请求并返回预设结果。
     * @param templateText 模板文本。
     * @return 预设的匹配结果。
     */
    MatchResult match(
        std::string_view templateText,
        bool color,
        const NormalizedRect&,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) override {
        (void)color;
        matchedPaths.emplace_back(templateText);
        thresholds.push_back(threshold);
        budgets.push_back(budgetMillis);
        requestIds.push_back(requestId);
        ++matchCalls;
        currentTime += matchAdvanceMs;
        if (matchSequence.empty()) return testResult;
        const size_t index = matchSequenceIndex < matchSequence.size()
            ? matchSequenceIndex
            : matchSequence.size() - 1;
        ++matchSequenceIndex;
        return matchSequence[index];
    }

    /**
     * @brief 返回预设的全部匹配结果。
     */
    std::vector<MatchResult> matchAll(
        std::string_view templateText,
        bool color,
        const NormalizedRect&,
        double threshold,
        int64_t budgetMillis,
        int64_t requestId
    ) override {
        (void)color;
        matchedPaths.emplace_back(templateText);
        thresholds.push_back(threshold);
        budgets.push_back(budgetMillis);
        requestIds.push_back(requestId);
        ++matchAllCalls;
        currentTime += matchAdvanceMs;
        return allResults;
    }

    void setSpeed(double speed) override { speeds.push_back(speed); }

    void writeTextFile(std::string_view path, std::string_view text) override {
        writtenFiles.emplace_back(std::string(path), std::string(text));
    }

    void makeFolder(std::string_view path) override {
        createdFolders.emplace_back(path);
    }

    void removePath(std::string_view path, bool folder) override {
        deletedPaths.emplace_back(std::string(path), folder);
    }

    bool strictVisionBudget() const override { return strictBudget; }

    /**
     * @brief 记录一次滑动输入。
     */
    struct Swipe {
        double x1;
        double y1;
        double x2;
        double y2;
        int64_t duration;
    };

    bool cancelRequested = false;
    int64_t currentTime = 0;
    MatchResult testResult;
    std::vector<std::string> logs;
    std::vector<int64_t> sleeps;
    std::vector<std::pair<double, double>> taps;
    std::vector<Swipe> swipes;
    std::vector<std::string> matchedPaths;
    std::vector<std::pair<std::string, std::string>> writtenFiles;
    std::vector<std::string> createdFolders;
    std::vector<std::pair<std::string, bool>> deletedPaths;
    std::vector<double> speeds;
    std::vector<double> thresholds;
    std::vector<int64_t> budgets;
    std::vector<int64_t> requestIds;
    int matchCalls = 0;
    int matchAllCalls = 0;
    int64_t matchAdvanceMs = 0;
    bool cancelOnSleep = false;
    bool strictBudget = false;
    std::vector<MatchResult> matchSequence;
    size_t matchSequenceIndex = 0;
    std::vector<MatchResult> allResults;
};

/**
 * @brief 测试用模板文本。
 */
const std::string DAILY_TEMPLATE = "TESTTEMPLATE";

/**
 * @brief 测试脚本解析器的语句和表达式生成。
 */
void testParser() {
    const std::string source = R"(
define MAIN_DAILY = "TESTTEMPLATE"
let $count = 0
let $items = ["A", "B"]
for $item in $items:
    let $count = $count + 1
    if $count == 1:
        print "first " + $item
    elif $count > 1:
        continue
    else:
        break
while $count < 3:
    let $count = $count + 1
match grey rect &MAIN_DAILY 0 0 1 1 300
if $FOUND:
    tap $MATCH_CX $MATCH_CY
match grey coord &MAIN_DAILY 0 0 1 1 500
swipe 0.1 0.2 0.3 0.4 300
wait 100
stop
)";
    const auto program = pcp::script::parseScript(source);
    CHECK(program.statements.size() == 11);
    CHECK(program.statements[0]->kind() == pcp::script::StatementKind::DEFINE);
    CHECK(program.statements[3]->kind() == pcp::script::StatementKind::FOR);
    CHECK(program.statements[4]->kind() == pcp::script::StatementKind::WHILE);
    CHECK(program.statements[5]->kind() == pcp::script::StatementKind::VISION);
    CHECK(program.statements[6]->kind() == pcp::script::StatementKind::IF);
    CHECK(program.statements[7]->kind() == pcp::script::StatementKind::VISION);
    CHECK(program.statements[8]->kind() == pcp::script::StatementKind::SWIPE);
    CHECK(program.statements[9]->kind() == pcp::script::StatementKind::WAIT);
    CHECK(program.statements[10]->kind() == pcp::script::StatementKind::STOP);

    bool failed = false;
    try {
        pcp::script::parseScript("if true:\n    print \"a\"\n  print \"b\"\n");
    } catch (const pcp::script::ScriptParseError&) {
        failed = true;
    }
    CHECK(failed);
}

/**
 * @brief 测试脚本运行时的变量、输入和视觉内置变量。
 */
void testRuntime() {
    FakeHost host(MatchResult{true, 0.25, 0.5, 0.1, 0.05, 0.94});
    const std::string source = R"(
define MAIN_DAILY = "TESTTEMPLATE"
let $count = 0
let $items = ["A", "B"]
for $item in $items:
    let $count = $count + 1
    if $count == 1:
        print "hit " + $item
    else:
        continue
while $count < 3:
    let $count = $count + 1
match grey rect &MAIN_DAILY 0 0 1 1 300
if $FOUND:
    tap $MATCH_CX $MATCH_CY
match grey coord &MAIN_DAILY 0 0 1 1 200
swipe 0.1 0.2 0.3 0.4 250
wait 50
print "score=" + $MATCH_SCORE
stop
print "after stop"
)";
    pcp::script::ScriptRuntime(host).execute(pcp::script::parseScript(source));

    CHECK(host.logs.size() == 2);
    CHECK(host.logs[0] == "hit A");
    CHECK(host.logs[1] == "score=0.94");
    CHECK(host.taps.size() == 1);
    CHECK_NEAR(host.taps[0].first, 0.30, 1e-9);
    CHECK_NEAR(host.taps[0].second, 0.525, 1e-9);
    CHECK(host.swipes.size() == 1);
    CHECK(host.swipes[0].duration == 250);
    CHECK(host.sleeps.size() == 1 && host.sleeps[0] == 50);
    CHECK(host.matchedPaths.size() == 2);
    CHECK(host.matchedPaths[0] == DAILY_TEMPLATE);
}

/**
 * @brief 测试等待视觉命中的超时轮询行为。
 */
void testMatchTimeout() {
    FakeHost host(MatchResult{false});
    pcp::script::ScriptRuntime(host).execute(
        pcp::script::parseScript(
            "define MAIN_DAILY = \"TESTTEMPLATE\"\n"
            "match grey rect &MAIN_DAILY 0 0 1 1 250\n"
            "print $FOUND\n"
        )
    );
    CHECK(host.sleeps.size() == 3);
    CHECK(host.sleeps[0] == 100);
    CHECK(host.sleeps[1] == 100);
    CHECK(host.sleeps[2] == 50);
    CHECK(host.logs.size() == 1 && host.logs[0] == "false");
}

/**
 * @brief 测试单次阈值和全部匹配结果。
 */
void testThresholdAndFindAll() {
    FakeHost host(MatchResult{true, 0.1, 0.2, 0.05, 0.06, 0.91});
    host.allResults = {
        MatchResult{true, 0.1, 0.2, 0.05, 0.06, 0.95},
        MatchResult{true, 0.6, 0.7, 0.05, 0.06, 0.90}
    };
    pcp::script::ScriptRuntime(host).execute(
        pcp::script::parseScript(
            "define MAIN_DAILY = \"TESTTEMPLATE\"\n"
            "match grey rect &MAIN_DAILY 0 0 1 1 250 0.9\n"
            "match_all grey rect &MAIN_DAILY 0 0 1 1 250 0.88\n"
            "print $MATCH_COUNT\n"
            "print $MATCHES[1][0]\n"
            "print $MATCHES[1][4]\n"
        )
    );
    CHECK(host.thresholds.size() == 2);
    CHECK_NEAR(host.thresholds[0], 0.9, 1e-9);
    CHECK_NEAR(host.thresholds[1], 0.88, 1e-9);
    CHECK(host.logs.size() == 3);
    CHECK(host.logs[0] == "2");
    CHECK(host.logs[1] == "0.6");
    CHECK(host.logs[2] == "0.9");
}

/**
 * @brief 测试视觉区域边界和非法坐标处理。
 */
void testVisionBoundary() {
    FakeHost host(MatchResult{true});
    pcp::script::ScriptRuntime(host).execute(
        pcp::script::parseScript(
            "define MAIN_DAILY = \"TESTTEMPLATE\"\n"
            "match grey rect &MAIN_DAILY 0.5 0.81 0.18 0.19 300\n"
            "match grey coord &MAIN_DAILY 0.5 0.81 0.68 1.0 300\n"
        )
    );
    CHECK(host.matchedPaths.size() == 2);

    bool rejected = false;
    try {
        FakeHost invalid(MatchResult{true});
        pcp::script::ScriptRuntime(invalid).execute(
            pcp::script::parseScript(
                "define MAIN_DAILY = \"TESTTEMPLATE\"\n"
                "match grey rect &MAIN_DAILY 0.5 0.81 0.68 1.0 300\n"
            )
        );
    } catch (const pcp::script::ScriptRuntimeError& error) {
        rejected = std::string(error.what()).find("rect uses x y width height") !=
                   std::string::npos;
    }
    CHECK(rejected);
}

/**
 * @brief 测试逻辑运算符的短路和优先级。
 */
void testLogicalOperators() {
    FakeHost host(MatchResult{true});
    pcp::script::ScriptRuntime(host).execute(
        pcp::script::parseScript(R"(
let $a = 1
let $b = 3
if ($a == 1) && ($b != 3):
    print "a"
if !($a < 5):
    print "b"
if ($a > $b):
    print "c"
if $a<5:
    print "d"
if ($a == 2) || ($b == 3):
    print "or"
if $b <= 3:
    print "le"
if (($a < 2) && (($b == 3) || ($a >= 9))):
    print "grouped"
)")
    );
    CHECK(host.logs.size() == 4);
    CHECK(host.logs[0] == "d");
    CHECK(host.logs[1] == "or");
    CHECK(host.logs[2] == "le");
    CHECK(host.logs[3] == "grouped");
}

// daily.rgba: little-endian width/height followed by ARGB pixels.
// Regenerate it from apps/android/app/src/main/assets/images/main/daily.png when the asset changes.

/**
 * @brief 读取测试用每日任务模板图像。
 * @return 模板图像。
 */
pcp::script::RgbaImage loadDaily() {
    std::ifstream input(TEST_DAILY_RAW, std::ios::binary);
    if (!input) throw std::runtime_error("Cannot open TEST_DAILY_RAW");
    std::uint32_t width = 0;
    std::uint32_t height = 0;
    input.read(reinterpret_cast<char*>(&width), sizeof(width));
    input.read(reinterpret_cast<char*>(&height), sizeof(height));
    std::vector<std::uint32_t> pixels(static_cast<size_t>(width) * height);
    input.read(
        reinterpret_cast<char*>(pixels.data()),
        static_cast<std::streamsize>(pixels.size() * sizeof(std::uint32_t))
    );
    return pcp::script::RgbaImage(
        static_cast<int>(width),
        static_cast<int>(height),
        std::move(pixels)
    );
}

/**
 * @brief 把带透明度图像绘制到测试屏幕缓冲区。
 * @param screen 屏幕像素缓冲区。
 * @param screenWidth 屏幕宽度。
 * @param left 绘制区域左侧坐标。
 * @param top 绘制区域顶部坐标。
 * @param image 待绘制图像。
 */
void drawOver(std::vector<std::uint32_t>& screen, int screenWidth, int left, int top, const pcp::script::RgbaImage& image) {
    for (int y = 0; y < image.height; ++y) {
        for (int x = 0; x < image.width; ++x) {
            const std::uint32_t src = image.at(x, y);
            const int alpha = static_cast<int>((src >> 24) & 0xFFu);
            if (alpha == 0) continue;
            const int inverse = 255 - alpha;
            const std::uint32_t dst = screen[static_cast<size_t>(top + y) * screenWidth + left + x];
            const int r = (static_cast<int>((src >> 16) & 0xFFu) * alpha +
                           static_cast<int>((dst >> 16) & 0xFFu) * inverse) / 255;
            const int g = (static_cast<int>((src >> 8) & 0xFFu) * alpha +
                           static_cast<int>((dst >> 8) & 0xFFu) * inverse) / 255;
            const int b = (static_cast<int>(src & 0xFFu) * alpha +
                           static_cast<int>(dst & 0xFFu) * inverse) / 255;
            screen[static_cast<size_t>(top + y) * screenWidth + left + x] =
                0xFF000000u | (static_cast<std::uint32_t>(r) << 16) |
                (static_cast<std::uint32_t>(g) << 8) | static_cast<std::uint32_t>(b);
        }
    }
}

/**
 * @brief 测试模板匹配、区域限制和空白屏幕结果。
 */
void testTemplateMatcher() {
    const auto daily = loadDaily();
    constexpr int screenWidth = 380;
    constexpr int screenHeight = 280;
    std::vector<std::uint32_t> background(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF303840u
    );
    drawOver(background, screenWidth, 90, 60, daily);
    const pcp::script::RgbaImage screen(screenWidth, screenHeight, std::move(background));

    pcp::script::TemplateMatcher matcher;
    const auto prepared = matcher.prepare(daily, false);
    const auto match = matcher.find(screen, prepared, nullptr, 0.9);
    CHECK(match.has_value());
    if (match) {
        CHECK(match->left == 90);
        CHECK(match->top == 60);
        CHECK(match->score >= 0.9);
    }
    const pcp::script::PixelRect roi{80, 50, 200, 180};
    const auto roiMatch = matcher.find(screen, prepared, &roi, 0.9);
    CHECK(roiMatch.has_value());
    if (roiMatch) {
        CHECK(roiMatch->left == 90);
        CHECK(roiMatch->top == 60);
    }

    std::vector<std::uint32_t> blankPixels(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF303840u
    );
    const pcp::script::RgbaImage blank(screenWidth, screenHeight, std::move(blankPixels));
    CHECK(!matcher.find(blank, prepared).has_value());

    std::vector<std::uint32_t> multiplePixels(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF303840u
    );
    drawOver(multiplePixels, screenWidth, 20, 30, daily);
    drawOver(multiplePixels, screenWidth, 200, 30, daily);
    const pcp::script::RgbaImage multiple(
        screenWidth,
        screenHeight,
        std::move(multiplePixels)
    );
    const auto all = matcher.findAll(multiple, prepared, nullptr, 0.9);
    CHECK(all.size() == 2);
}

}  // namespace

/**
 * @brief 运行全部脚本模块测试。
 * @return 测试失败返回非零值。
 */
/**
 * @brief 测试 range、len、连写比较、in、赋值与下标赋值。
 */
void testBuiltinsAndAssignment() {
    FakeHost host(MatchResult{true, 0.1, 0.2, 0.05, 0.06, 0.91});
    host.allResults = {
        MatchResult{true, 0.1, 0.2, 0.05, 0.06, 0.95},
        MatchResult{true, 0.6, 0.7, 0.05, 0.06, 0.90},
        MatchResult{true, 0.3, 0.4, 0.05, 0.06, 0.88}
    };
    const std::string source = R"(
define MAIN_DAILY = "TESTTEMPLATE"
let $sum = 0
for $i in range(5):
    $sum = $sum + $i
let $desc = range(5, 0, -2)
let $steps = range(0, 10, 3)
let $picked = range(2, 4)
match_all grey rect &MAIN_DAILY 0 0 1 1 250 0.85
let $count = len($MATCHES)
let $first = $MATCHES[0][0]
let $list = [1, 2]
$list[0] = true
let $inside = 0.26 < 0.3 < 0.36
let $outside = 0.5 < 0.3 < 0.36
let $member = 2 in [1, 2, 3]
let $notMember = 5 in [1, 2, 3]
let $text = "bc" in "abcd"
print "sum=" + $sum
print "desc=" + $desc[0] + "," + $desc[1] + "," + $desc[2]
print "steps=" + $steps[0] + "," + $steps[1] + "," + $steps[2] + "," + $steps[3]
print "picked=" + $picked[0] + "," + $picked[1]
print "count=" + $count
print "first=" + $first
print "flag=" + $list[0]
print "inside=" + $inside
print "outside=" + $outside
print "member=" + $member
print "notMember=" + $notMember
print "text=" + $text
)";
    pcp::script::ScriptRuntime(host).execute(pcp::script::parseScript(source));

    CHECK(host.logs.size() == 12);
    CHECK(host.logs[0] == "sum=10");
    CHECK(host.logs[1] == "desc=5,3,1");
    CHECK(host.logs[2] == "steps=0,3,6,9");
    CHECK(host.logs[3] == "picked=2,3");
    CHECK(host.logs[4] == "count=3");
    CHECK(host.logs[5] == "first=0.1");
    CHECK(host.logs[6] == "flag=true");
    CHECK(host.logs[7] == "inside=true");
    CHECK(host.logs[8] == "outside=false");
    CHECK(host.logs[9] == "member=true");
    CHECK(host.logs[10] == "notMember=false");
    CHECK(host.logs[11] == "text=true");
}

/**
 * @brief 测试字符串与文件、目录操作。
 */
void testFiles() {
    FakeHost host(MatchResult{});
    const std::string source =
        "let $str = \"test1\\ntest2\\n  test3\"\n"
        "let $path = \"/data/app/a.json\"\n"
        "create file $path $str\n"
        "create folder \"/data/app/test\"\n"
        "delete file \"/data/app/a.json\"\n"
        "delete folder \"/storage/emulated/0/cache\"\n"
        "print len($str)\n";
    pcp::script::ScriptRuntime(host).execute(pcp::script::parseScript(source));

    CHECK(host.writtenFiles.size() == 1);
    CHECK(host.writtenFiles[0].first == "/data/app/a.json");
    CHECK(host.writtenFiles[0].second == "test1\ntest2\n  test3");
    CHECK(host.createdFolders.size() == 1 && host.createdFolders[0] == "/data/app/test");
    CHECK(host.deletedPaths.size() == 2);
    CHECK(host.deletedPaths[0].first == "/data/app/a.json" && !host.deletedPaths[0].second);
    CHECK(host.deletedPaths[1].first == "/storage/emulated/0/cache" && host.deletedPaths[1].second);
    CHECK(host.logs.size() == 1 && host.logs[0] == "19");

    FakeHost speedHost(MatchResult{});
    pcp::script::ScriptRuntime(speedHost).execute(
        pcp::script::parseScript("let $s = 2.5\nspeed $s\n")
    );
    CHECK(speedHost.speeds.size() == 1 && std::abs(speedHost.speeds[0] - 2.5) < 1e-9);

    bool speedRejected = false;
    try {
        FakeHost invalidSpeed(MatchResult{});
        pcp::script::ScriptRuntime(invalidSpeed).execute(
            pcp::script::parseScript("speed -1\n")
        );
    } catch (const pcp::script::ScriptRuntimeError& error) {
        speedRejected = std::string(error.what()).find("negative") != std::string::npos;
    }
    CHECK(speedRejected);

    bool rejected = false;
    try {
        FakeHost invalid(MatchResult{});
        pcp::script::ScriptRuntime(invalid).execute(
            pcp::script::parseScript("create folder \"relative/path\"\n")
        );
    } catch (const pcp::script::ScriptRuntimeError& error) {
        rejected = std::string(error.what()).find("must start with") != std::string::npos;
    }
    CHECK(rejected);
}

/**
 * @brief 测试模板文本的录制高度与按目标尺寸解码。
 */
void testTemplateCodecScale() {
    std::vector<std::uint32_t> pixels(64 * 48);
    for (int y = 0; y < 48; y++)
        for (int x = 0; x < 64; x++) {
            const std::uint32_t value = ((x / 8 + y / 8) % 2 == 0) ? 0xFFFFFFFFu : 0xFF000000u;
            pixels[static_cast<size_t>(y) * 64 + x] = value;
        }
    const pcp::script::RgbaImage image(64, 48, pixels);
    const std::string text = pcp::script::encodeTemplateImage(image, 0.5, false, 1080);
    CHECK(pcp::script::templateReferenceHeight(text) == 1080);

    const pcp::script::RgbaImage smaller = pcp::script::decodeTemplateImage(text, 32, 24);
    CHECK(smaller.width == 32 && smaller.height == 24);
    const pcp::script::RgbaImage larger = pcp::script::decodeTemplateImage(text, 128, 96);
    CHECK(larger.width == 128 && larger.height == 96);
    const pcp::script::RgbaImage native = pcp::script::decodeTemplateImage(text);
    CHECK(native.width == 64 && native.height == 48);
}

/**
 * @brief 测试纯色、低方差与同均值异纹理评分。
 */
void testRobustScoring() {
    pcp::script::TemplateMatcher matcher;
    const pcp::script::RgbaImage red(
        8, 8, std::vector<std::uint32_t>(64, 0xFFFF0000u)
    );
    const pcp::script::RgbaImage yellow(
        8, 8, std::vector<std::uint32_t>(64, 0xFFFFFF00u)
    );
    const pcp::script::TemplateMatcher::Template redTemplate = matcher.prepare(red, true);
    const auto redRegion = matcher.prepareRegion(red, nullptr, true);
    const auto yellowRegion = matcher.prepareRegion(yellow, nullptr, true);
    CHECK(redRegion.has_value());
    CHECK(yellowRegion.has_value());
    if (redRegion && yellowRegion) {
        const auto redHit = matcher.findBest(*redRegion, redTemplate, 0.82);
        CHECK(redHit.matches.size() == 1);
        CHECK(redHit.bestScore >= 0.999);
        const auto yellowHit = matcher.findBest(*yellowRegion, redTemplate, 0.82);
        CHECK(yellowHit.matches.empty());
        CHECK(yellowHit.bestScore < 0.5);
    }

    // 纯色灰度：同色满分、异色按逐点误差衰减。
    const pcp::script::RgbaImage white(
        8, 8, std::vector<std::uint32_t>(64, 0xFFFFFFFFu)
    );
    const pcp::script::RgbaImage black(
        8, 8, std::vector<std::uint32_t>(64, 0xFF000000u)
    );
    const pcp::script::TemplateMatcher::Template whiteTemplate = matcher.prepare(white, false);
    const auto whiteRegion = matcher.prepareRegion(white, nullptr, false);
    const auto blackRegion = matcher.prepareRegion(black, nullptr, false);
    CHECK(whiteRegion.has_value() && blackRegion.has_value());
    if (whiteRegion && blackRegion) {
        const auto same = matcher.findBest(*whiteRegion, whiteTemplate, 0.82);
        CHECK(same.matches.size() == 1);
        const auto diff = matcher.findBest(*blackRegion, whiteTemplate, 0.82);
        CHECK(diff.matches.empty());
        CHECK(diff.bestScore < 0.5);
    }

    // 一侧平坦、一侧有纹理：不能仅因均值接近就判为高分。
    std::vector<std::uint32_t> checker(64);
    for (int y = 0; y < 8; ++y) {
        for (int x = 0; x < 8; ++x) {
            checker[static_cast<size_t>(y) * 8 + x] =
                ((x + y) & 1) ? 0xFFFFFFFFu : 0xFF000000u;
        }
    }
    const pcp::script::RgbaImage checkerImage(8, 8, checker);
    const pcp::script::RgbaImage gray(
        8, 8, std::vector<std::uint32_t>(64, 0xFF7F7F7Fu)
    );
    const pcp::script::TemplateMatcher::Template checkerTemplate =
        matcher.prepare(checkerImage, false);
    const auto grayRegion = matcher.prepareRegion(gray, nullptr, false);
    CHECK(grayRegion.has_value());
    if (grayRegion) {
        const auto result = matcher.findBest(*grayRegion, checkerTemplate, 0.82);
        CHECK(result.matches.empty());
        CHECK(result.bestScore < 0.5);
    }
}

/**
 * @brief 测试透明细线/奇数列模板的严格采样保证。
 */
void testTransparentSampling() {
    constexpr int width = 100;
    constexpr int height = 100;
    std::vector<std::uint32_t> pixels(static_cast<size_t>(width) * height, 0u);
    for (int y = 0; y < height; ++y) {
        for (int x = 1; x < width; x += 2) {
            const int r = (x * 13 + y * 7) & 0xFF;
            const int g = (x * 3 + y * 17) & 0xFF;
            const int b = (x * 5 + y * 11) & 0xFF;
            pixels[static_cast<size_t>(y) * width + x] =
                0xFF000000u | (static_cast<std::uint32_t>(r) << 16) |
                (static_cast<std::uint32_t>(g) << 8) | static_cast<std::uint32_t>(b);
        }
    }
    const pcp::script::RgbaImage image(width, height, pixels);
    pcp::script::TemplateMatcher matcher;
    const auto prepared = matcher.prepare(image, false);
    CHECK(prepared.sampleCount() == 2048);

    constexpr int screenWidth = 200;
    constexpr int screenHeight = 200;
    std::vector<std::uint32_t> screenPixels(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF102030u
    );
    drawOver(screenPixels, screenWidth, 100, 100, image);
    // drawOver 从左上角绘制到指定位置，这里手动改为 (10,10) 以进入搜索范围。
    std::fill(screenPixels.begin(), screenPixels.end(), 0xFF102030u);
    drawOver(screenPixels, screenWidth, 10, 10, image);
    const pcp::script::RgbaImage screen(screenWidth, screenHeight, std::move(screenPixels));
    const auto match = matcher.find(screen, prepared, nullptr, 0.95, false);
    CHECK(match.has_value());
    if (match) {
        CHECK(match->left == 10);
        CHECK(match->top == 10);
    }
}

/**
 * @brief 测试粗搜索步长 > 1 时末行/末列（边界）位置不会漏检。
 */
void testEdgeCoverage() {
    constexpr int templateWidth = 10;
    constexpr int templateHeight = 10;
    std::vector<std::uint32_t> templatePixels(
        static_cast<size_t>(templateWidth) * templateHeight
    );
    for (int y = 0; y < templateHeight; ++y) {
        for (int x = 0; x < templateWidth; ++x) {
            const int v = ((x * 31 + y * 17) % 200) + 20;
            templatePixels[static_cast<size_t>(y) * templateWidth + x] =
                0xFF000000u | (static_cast<std::uint32_t>(v) << 16) |
                (static_cast<std::uint32_t>((v * 3) & 0xFF) << 8) |
                static_cast<std::uint32_t>((v * 7) & 0xFF);
        }
    }
    const pcp::script::RgbaImage tmpl(templateWidth, templateHeight, templatePixels);
    constexpr int screenWidth = 399;
    constexpr int screenHeight = 399;
    std::vector<std::uint32_t> screenPixels(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF404040u
    );
    const int targetX = screenWidth - templateWidth;
    const int targetY = screenHeight - templateHeight;
    drawOver(screenPixels, screenWidth, targetX, targetY, tmpl);
    const pcp::script::RgbaImage screen(screenWidth, screenHeight, std::move(screenPixels));
    pcp::script::TemplateMatcher matcher;
    const auto prepared = matcher.prepare(tmpl, false);
    const auto region = matcher.prepareRegion(screen, nullptr, false);
    CHECK(region.has_value());
    if (region) {
        const auto result = matcher.findBest(*region, prepared, 0.9);
        CHECK(result.complete);
        CHECK(!result.matches.empty());
        if (!result.matches.empty()) {
            CHECK(result.matches[0].left == targetX);
            CHECK(result.matches[0].top == targetY);
        }
    }
    const auto found = matcher.find(screen, prepared, nullptr, 0.9, false);
    CHECK(found.has_value());
    if (found) CHECK(found->left == targetX && found->top == targetY);
}

/**
 * @brief 测试批量多尺度搜索、预算取消与未搜索尺度占位。
 */
void testMultiScaleSearch() {
    constexpr int baseWidth = 16;
    constexpr int baseHeight = 16;
    std::vector<std::uint32_t> basePixels(
        static_cast<size_t>(baseWidth) * baseHeight
    );
    for (int y = 0; y < baseHeight; ++y) {
        for (int x = 0; x < baseWidth; ++x) {
            const int v = ((x * 23 + y * 29) % 180) + 30;
            basePixels[static_cast<size_t>(y) * baseWidth + x] =
                0xFF000000u | (static_cast<std::uint32_t>(v) << 16) |
                (static_cast<std::uint32_t>((v * 5) & 0xFF) << 8) |
                static_cast<std::uint32_t>((v * 11) & 0xFF);
        }
    }
    const pcp::script::RgbaImage base(baseWidth, baseHeight, basePixels);
    const auto report = pcp::script::encodeTemplateImageReport(base, 0.82, false, 120);
    CHECK(!report.text.empty());
    CHECK(report.achieved);
    CHECK(report.similarity >= 0.82);
    CHECK(!report.text.empty());

    const pcp::script::RgbaImage scaled = pcp::script::decodeTemplateImage(report.text, 24, 24);
    constexpr int screenWidth = 120;
    constexpr int screenHeight = 100;
    std::vector<std::uint32_t> screenPixels(
        static_cast<size_t>(screenWidth) * screenHeight,
        0xFF303840u
    );
    drawOver(screenPixels, screenWidth, 30, 40, scaled);
    const pcp::script::RgbaImage screen(screenWidth, screenHeight, std::move(screenPixels));
    const std::vector<std::pair<int, int>> sizes = {{16, 16}, {24, 24}, {8, 8}};
    const auto result = pcp::script::searchMultiScale(
        report.text, screen, sizes, false, 0.85, false, 1, 5'000, nullptr
    );
    CHECK(result.status == pcp::script::VisionStatusCode::OK);
    CHECK(result.scales.size() == sizes.size());
    if (result.scales.size() == sizes.size()) {
        CHECK(result.scales[1].width == 24 && result.scales[1].height == 24);
        CHECK(result.scales[1].complete);
        CHECK(result.scales[1].bestScore >= 0.85);
        CHECK(!result.scales[1].matches.empty());
        if (!result.scales[1].matches.empty()) {
            CHECK(result.scales[1].matches[0].left == 30);
            CHECK(result.scales[1].matches[0].top == 40);
        }
        // 未命中的尺度仍记录真实最佳分，不用 0 冒充。
        CHECK(result.scales[0].bestScore > -1.0);
        // 24x24 命中后不再穷举后续备用尺度。
        CHECK(!result.scales[2].complete);
        CHECK(result.scales[2].bestScore == -2.0);
    }

    // 首选尺度命中即短路，备用尺度只占位。
    const std::vector<std::pair<int, int>> preferredFirst = {
        {24, 24}, {16, 16}, {8, 8}
    };
    const auto preferredResult = pcp::script::searchMultiScale(
        report.text, screen, preferredFirst, false, 0.85, false, 1, 5'000, nullptr
    );
    CHECK(preferredResult.status == pcp::script::VisionStatusCode::OK);
    CHECK(preferredResult.scales.size() == preferredFirst.size());
    if (preferredResult.scales.size() == preferredFirst.size()) {
        CHECK(preferredResult.scales[0].complete);
        CHECK(!preferredResult.scales[0].matches.empty());
        CHECK(!preferredResult.scales[1].complete);
        CHECK(preferredResult.scales[1].bestScore == -2.0);
        CHECK(!preferredResult.scales[2].complete);
    }

    // 首选尺度未命中时才回退到后续候选尺度（错误参考高度场景）。
    const std::vector<std::pair<int, int>> fallbackSizes = {{16, 16}, {24, 24}};
    const auto fallbackResult = pcp::script::searchMultiScale(
        report.text, screen, fallbackSizes, false, 0.85, false, 1, 5'000, nullptr
    );
    CHECK(fallbackResult.status == pcp::script::VisionStatusCode::OK);
    if (fallbackResult.scales.size() == fallbackSizes.size()) {
        CHECK(fallbackResult.scales[0].complete);
        CHECK(fallbackResult.scales[0].matches.empty());
        CHECK(fallbackResult.scales[0].bestScore > -2.0);
        CHECK(fallbackResult.scales[1].complete);
        CHECK(!fallbackResult.scales[1].matches.empty());
    }

    // 负样本：全部候选完整搜索无命中，状态仍为 Ok 且所有尺度 complete。
    const pcp::script::RgbaImage blank(
        screenWidth, screenHeight,
        std::vector<std::uint32_t>(
            static_cast<size_t>(screenWidth) * screenHeight, 0xFF303840u)
    );
    const auto missResult = pcp::script::searchMultiScale(
        report.text, blank, fallbackSizes, false, 0.95, false, 1, 5'000, nullptr
    );
    CHECK(missResult.status == pcp::script::VisionStatusCode::OK);
    if (missResult.scales.size() == fallbackSizes.size()) {
        CHECK(missResult.scales[0].complete && missResult.scales[1].complete);
        CHECK(missResult.scales[0].matches.empty());
        CHECK(missResult.scales[1].matches.empty());
    }

    // 显式全量策略：allScales=true 时完整搜索所有候选并保留各尺度结果。
    const auto fullResult = pcp::script::searchMultiScale(
        report.text, screen, preferredFirst, false, 0.85, false, 1, 5'000, nullptr, true
    );
    CHECK(fullResult.status == pcp::script::VisionStatusCode::OK);
    if (fullResult.scales.size() == preferredFirst.size()) {
        CHECK(fullResult.scales[0].complete);
        CHECK(fullResult.scales[1].complete);
        CHECK(fullResult.scales[2].complete);
    }

    // RGB 模式首选命中与灰度模式同样短路。
    {
        const auto colorReport = pcp::script::encodeTemplateImageReport(base, 0.82, true, 120);
        CHECK(!colorReport.text.empty());
        const pcp::script::RgbaImage colorScaled =
            pcp::script::decodeTemplateImage(colorReport.text, 24, 24);
        std::vector<std::uint32_t> colorPixels(
            static_cast<size_t>(screenWidth) * screenHeight, 0xFF303840u
        );
        drawOver(colorPixels, screenWidth, 30, 40, colorScaled);
        const pcp::script::RgbaImage colorScreen(
            screenWidth, screenHeight, std::move(colorPixels)
        );
        const auto colorResult = pcp::script::searchMultiScale(
            colorReport.text,
            colorScreen,
            preferredFirst,
            true,
            0.85,
            false,
            1,
            5'000,
            nullptr
        );
        CHECK(colorResult.status == pcp::script::VisionStatusCode::OK);
        if (!colorResult.scales.empty()) {
            CHECK(colorResult.scales[0].complete);
            CHECK(!colorResult.scales[0].matches.empty());
            if (!colorResult.scales[0].matches.empty()) {
                CHECK(colorResult.scales[0].matches[0].left == 30);
                CHECK(colorResult.scales[0].matches[0].top == 40);
            }
        }
    }

    // 同尺度多目标 match_all：完整返回首选尺度的全部非重叠命中。
    {
        constexpr int multiWidth = 140;
        constexpr int multiHeight = 100;
        std::vector<std::uint32_t> multiPixels(
            static_cast<size_t>(multiWidth) * multiHeight, 0xFF303840u
        );
        drawOver(multiPixels, multiWidth, 8, 10, scaled);
        drawOver(multiPixels, multiWidth, 70, 20, scaled);
        const pcp::script::RgbaImage multiScreen(
            multiWidth, multiHeight, std::move(multiPixels)
        );
        const auto multiResult = pcp::script::searchMultiScale(
            report.text,
            multiScreen,
            preferredFirst,
            false,
            0.85,
            true,
            64,
            5'000,
            nullptr
        );
        CHECK(multiResult.status == pcp::script::VisionStatusCode::OK);
        if (!multiResult.scales.empty()) {
            CHECK(multiResult.scales[0].complete);
            CHECK(multiResult.scales[0].matches.size() == 2);
            bool firstFound = false;
            bool secondFound = false;
            for (const auto& match : multiResult.scales[0].matches) {
                if (match.left == 8 && match.top == 10) firstFound = true;
                if (match.left == 70 && match.top == 20) secondFound = true;
            }
            CHECK(firstFound && secondFound);
            CHECK(!multiResult.scales[1].complete);
        }
    }

    // 异尺度多目标显式全量策略：各尺度完整搜索并保留跨尺度结果。
    {
        constexpr int multiWidth = 160;
        constexpr int multiHeight = 100;
        const pcp::script::RgbaImage small =
            pcp::script::decodeTemplateImage(report.text, 16, 16);
        std::vector<std::uint32_t> multiPixels(
            static_cast<size_t>(multiWidth) * multiHeight, 0xFF303840u
        );
        drawOver(multiPixels, multiWidth, 10, 10, small);
        drawOver(multiPixels, multiWidth, 60, 10, scaled);
        const pcp::script::RgbaImage multiScreen(
            multiWidth, multiHeight, std::move(multiPixels)
        );
        const std::vector<std::pair<int, int>> crossSizes = {{16, 16}, {24, 24}};
        const auto crossResult = pcp::script::searchMultiScale(
            report.text,
            multiScreen,
            crossSizes,
            false,
            0.9,
            true,
            64,
            20'000,
            nullptr,
            true
        );
        CHECK(crossResult.status == pcp::script::VisionStatusCode::OK);
        if (crossResult.scales.size() == crossSizes.size()) {
            CHECK(crossResult.scales[0].complete);
            CHECK(crossResult.scales[1].complete);
            bool smallFound = false;
            bool largeFound = false;
            for (const auto& match : crossResult.scales[0].matches) {
                if (match.left == 10 && match.top == 10) smallFound = true;
            }
            for (const auto& match : crossResult.scales[1].matches) {
                if (match.left == 60 && match.top == 10) largeFound = true;
            }
            CHECK(smallFound);
            CHECK(largeFound);
        }
    }

    std::atomic<bool> cancelled{true};
    const auto cancelledResult = pcp::script::searchMultiScale(
        report.text, screen, sizes, false, 0.85, false, 1, 5'000, &cancelled
    );
    CHECK(cancelledResult.status == pcp::script::VisionStatusCode::CANCELLED);
}

/**
 * @brief 测试模板编解码畸形输入与质量报告字段一致性。
 */
void testTemplateCodecRobustness() {
    std::vector<std::uint32_t> pixels(32 * 32);
    for (int y = 0; y < 32; ++y) {
        for (int x = 0; x < 32; ++x) {
            pixels[static_cast<size_t>(y) * 32 + x] =
                ((x / 4 + y / 4) & 1) ? 0xFFEEEEEEu : 0xFF101010u;
        }
    }
    const pcp::script::RgbaImage image(32, 32, pixels);
    const auto report = pcp::script::encodeTemplateImageReport(image, 0.5, false, 0);
    CHECK(!report.text.empty());
    CHECK(report.similarity >= 0.0 && report.similarity <= 1.0);
    CHECK(pcp::script::templateReferenceHeight(report.text) == 0);

    auto expectInvalid = [](const std::string& text) {
        const bool sizeOk = pcp::script::templateSize(text, nullptr, nullptr);
        int infoWidth = 0;
        int infoHeight = 0;
        int infoReference = -1;
        const bool infoOk =
            pcp::script::templateInfo(text, &infoWidth, &infoHeight, &infoReference);
        CHECK(sizeOk == infoOk);
        bool invalid = !sizeOk;
        if (sizeOk) {
            try {
                (void)pcp::script::decodeTemplateImage(text);
            } catch (const std::exception&) {
                invalid = true;
            }
        }
        CHECK(invalid);
    };
    expectInvalid("");
    expectInvalid("0");
    expectInvalid("0!!!!");
    expectInvalid(std::string(2'000'002, '0'));
    {
        int width = 0;
        int height = 0;
        int referenceHeight = -1;
        CHECK(pcp::script::templateInfo(report.text, &width, &height, &referenceHeight));
        CHECK(width == 32 && height == 32 && referenceHeight == 0);
    }

    // 固定截断与伪随机输入均不得崩溃或分配失控。
    for (size_t length = 0; length < report.text.size(); length += 3) {
        try {
            (void)pcp::script::decodeTemplateImage(report.text.substr(0, length));
        } catch (const std::exception&) {
        }
    }
    std::uint32_t state = 0x12345678u;
    const std::string alphabet =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz!$%&*+-./:<=>?@^_|~";
    for (int round = 0; round < 64; ++round) {
        std::string text;
        text.push_back(alphabet[round % 4]);
        for (int i = 0; i < 64; ++i) {
            state = state * 1664525u + 1013904223u;
            text.push_back(alphabet[(state >> 16) % alphabet.size()]);
        }
        try {
            (void)pcp::script::decodeTemplateImage(text);
        } catch (const std::exception&) {
        }
    }
}

/**
 * @brief 测试仓库既有脚本中的旧模板文本仍可解码。
 */
void testLegacyTemplateCorpus() {
    const char* corpus[] = {
        "01Z4Sy=*qy=B$$y6~/9~U-<|P3Ahsw|WLJBDCwC>a*zdopkF&-C8csxWvVmlz|T04^",
        "2P:@|eK>$pxs94>%b=G<3^utb&@Ff4nhmTd@2isAL&!p<6B_3t",
        "014jKVl_U2*C~BhvPpM?5Ea6?Z0+5k0V<g0z0eG=!41PLEF&kH~mMDM.h*oXtwq!+Js-uy^iWlSqhEiKD=dAEUMFFLLN/Ln$8oh",
        "0yo<tUiK%KK0::7qMxUYRb!q~o>.~E!Ly<1UAG7dRZgOYo7q=TzjxeaO_VtQ>s<wr5Pt$x!u6a5<cr3_TdYPemhW3p&Voi:Rj11Gp$",
        "2P=xfv^Zuyph7+?&5?EBm3<|t>|/8I<n25C=EA|t:WKkf8jHX.CGD0b61!iMz*X",
        "01n^YABGF0c7dqmARQr|tSXKKu<%",
        "0OeJTyCzt||XdOor!y-ibinjF7acEG!pLRGpLG=c"
    };
    for (const char* text : corpus) {
        int width = 0;
        int height = 0;
        CHECK(pcp::script::templateSize(text, &width, &height));
        CHECK(width > 0 && height > 0);
        int infoWidth = 0;
        int infoHeight = 0;
        int infoReference = 0;
        CHECK(pcp::script::templateInfo(text, &infoWidth, &infoHeight, &infoReference));
        CHECK(infoWidth == width && infoHeight == height);
        CHECK(infoReference == pcp::script::templateReferenceHeight(text));
        bool decodedOk = true;
        try {
            const pcp::script::RgbaImage image = pcp::script::decodeTemplateImage(text);
            CHECK(image.width == width && image.height == height);
            CHECK(image.pixels.size() == static_cast<size_t>(width) * height);
            const pcp::script::RgbaImage scaled =
                pcp::script::decodeTemplateImage(text, (width + 1) / 2, (height + 1) / 2);
            CHECK(scaled.width == (width + 1) / 2 && scaled.height == (height + 1) / 2);
            CHECK(pcp::script::templateReferenceHeight(text) >= 0);
        } catch (const std::exception&) {
            decodedOk = false;
        }
        CHECK(decodedOk);
    }
}

/**
 * @brief 测试运行时预算协议、永久错误、取消和超大 duration。
 */
void testRuntimeBudget() {
    // 省略 timeout：一次尝试，预算为独立安全上限。
    {
        FakeHost host(MatchResult{false});
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.budgets.size() == 1 && host.budgets[0] == 5'000);
        CHECK(host.sleeps.empty());
    }
    // timeout=0：同样只尝试一次，不跳过执行。
    {
        FakeHost host(MatchResult{false});
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 0\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.budgets.size() == 1 && host.budgets[0] == 5'000);
    }
    // 正 timeout：兼容模式下每次 fetch 使用独立安全上限，截止后不再启动新 fetch。
    {
        FakeHost host(MatchResult{false});
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 250\n"
            )
        );
        CHECK(host.matchCalls == 3);
        CHECK(host.budgets.size() == 3);
        if (host.budgets.size() == 3) {
            CHECK(host.budgets[0] == 5'000);
            CHECK(host.budgets[1] == 5'000);
            CHECK(host.budgets[2] == 5'000);
        }
        CHECK(host.sleeps.size() == 3);
        CHECK(host.sleeps[2] == 50);
    }
    // sleep 跨过截止时间后不再启动过期 fetch。
    {
        FakeHost host(MatchResult{false});
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 50\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.sleeps.size() == 1 && host.sleeps[0] == 50);
    }
    // 旧 PCS 语义：首次识别可以超过 timeout 轮询窗口完成并成功返回。
    {
        FakeHost host(MatchResult{true, 0.2, 0.3, 0.1, 0.1, 0.95});
        host.matchAdvanceMs = 300;
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 200\nprint $FOUND\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.logs.size() == 1 && host.logs[0] == "true");
    }
    // 100ms/300ms 短 timeout：首次 fetch 未命中且已过窗口后不再新一轮。
    {
        FakeHost host(MatchResult{false});
        host.matchAdvanceMs = 300;
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 100\nprint $FOUND\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.budgets.size() == 1 && host.budgets[0] == 5'000);
        CHECK(host.sleeps.empty());
        CHECK(host.logs.size() == 1 && host.logs[0] == "false");
    }
    // 轮询窗口内首次未命中、后一次命中：窗口到期后不再轮询但已命中可返回。
    {
        FakeHost host(MatchResult{false});
        host.matchAdvanceMs = 100;
        host.matchSequence = {
            MatchResult{false},
            MatchResult{true, 0.2, 0.3, 0.1, 0.1, 0.95}
        };
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 300\nprint $FOUND\n"
            )
        );
        CHECK(host.matchCalls == 2);
        CHECK(host.budgets.size() == 2 && host.budgets[1] == 5'000);
        CHECK(host.logs.size() == 1 && host.logs[0] == "true");
    }
    // 可选严格模式：timeout 作为单次 fetch 剩余预算，迟到成功丢弃。
    {
        FakeHost host(MatchResult{true, 0.2, 0.3, 0.1, 0.1, 0.95});
        host.strictBudget = true;
        host.matchAdvanceMs = 300;
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 200\nprint $FOUND\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.budgets.size() == 1 && host.budgets[0] == 200);
        CHECK(host.logs.size() == 1 && host.logs[0] == "false");
    }
    {
        FakeHost host(MatchResult{false});
        host.strictBudget = true;
        host.matchAdvanceMs = 150;
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 100\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.budgets.size() == 1 && host.budgets[0] == 100);
        CHECK(host.sleeps.empty());
    }
    // 永久错误立即退出，不轮询不 sleep。
    {
        MatchResult permanent{false, 0, 0, 0, 0, 0,
            static_cast<int>(pcp::script::MatchStatus::INVALID_TEMPLATE)};
        FakeHost host(permanent);
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\nmatch grey rect &A 0 0 1 1 1000\nprint $FOUND\n"
            )
        );
        CHECK(host.matchCalls == 1);
        CHECK(host.sleeps.empty());
        CHECK(host.logs.size() == 1 && host.logs[0] == "false");
    }
    // 取消优先于成功：宿主在 sleep 时请求取消。
    {
        FakeHost host(MatchResult{false});
        host.cancelOnSleep = true;
        bool cancelled = false;
        try {
            pcp::script::ScriptRuntime(host).execute(
                pcp::script::parseScript(
                    "define A = \"T\"\nmatch grey rect &A 0 0 1 1 500\n"
                )
            );
        } catch (const pcp::script::ScriptCancelled&) {
            cancelled = true;
        }
        CHECK(cancelled);
    }
    // 超大 duration 在转换前被拒绝。
    {
        FakeHost host(MatchResult{});
        bool rejected = false;
        try {
            pcp::script::ScriptRuntime(host).execute(
                pcp::script::parseScript("wait 3000000000\n")
            );
        } catch (const pcp::script::ScriptRuntimeError&) {
            rejected = true;
        }
        CHECK(rejected);
        CHECK(host.sleeps.empty());
    }
    // 请求编号按视觉指令递增，轮询复用同一编号。
    {
        FakeHost host(MatchResult{false});
        pcp::script::ScriptRuntime(host).execute(
            pcp::script::parseScript(
                "define A = \"T\"\n"
                "match grey rect &A 0 0 1 1 150\n"
                "match grey rect &A 0 0 1 1 0\n"
            )
        );
        CHECK(host.matchCalls == 3);
        CHECK(host.requestIds.size() == 3);
        if (host.requestIds.size() == 3) {
            CHECK(host.requestIds[0] == 1);
            CHECK(host.requestIds[1] == 1);
            CHECK(host.requestIds[2] == 2);
        }
    }
}

int main() {
    try {
        testParser();
        testRuntime();
        testMatchTimeout();
        testThresholdAndFindAll();
        testVisionBoundary();
        testLogicalOperators();
        testTemplateMatcher();
        testBuiltinsAndAssignment();
        testFiles();
        testTemplateCodecScale();
        testRobustScoring();
        testTransparentSampling();
        testEdgeCoverage();
        testMultiScaleSearch();
        testTemplateCodecRobustness();
        testLegacyTemplateCorpus();
        testRuntimeBudget();
    } catch (const std::exception& error) {
        std::cerr << "uncaught exception: " << error.what() << "\n";
        return 2;
    }
    if (failures != 0) {
        std::cerr << failures << " test(s) failed\n";
        return 1;
    }
    std::cout << "all script tests passed\n";
    return 0;
}
