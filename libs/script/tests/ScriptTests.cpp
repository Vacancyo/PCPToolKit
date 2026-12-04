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

int gFailures = 0;

/**
 * @brief 检查测试条件并记录失败。
 * @param condition 测试条件。
 * @param expression 条件原文。
 * @param line 调用所在行号。
 */
void check(bool condition, const char* expression, int line) {
    if (condition) return;
    std::cerr << "line " << line << ": CHECK failed: " << expression << "\n";
    ++gFailures;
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
    ++gFailures;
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
    explicit FakeHost(MatchResult result) : result_(result) {}

    /**
     * @brief 返回测试宿主的取消状态。
     * @return 取消状态。
     */
    bool cancelled() const override { return cancelled_; }

    /**
     * @brief 返回测试宿主当前毫秒时间。
     * @return 当前毫秒时间。
     */
    int64_t nowMillis() const override { return now_; }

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
        now_ += milliseconds;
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
        double threshold
    ) override {
        matchedPaths.emplace_back(templateText);
        thresholds.push_back(threshold);
        return result_;
    }

    /**
     * @brief 返回预设的全部匹配结果。
     */
    std::vector<MatchResult> matchAll(
        std::string_view templateText,
        bool color,
        const NormalizedRect&,
        double threshold
    ) override {
        matchedPaths.emplace_back(templateText);
        thresholds.push_back(threshold);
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

    bool cancelled_ = false;
    int64_t now_ = 0;
    MatchResult result_;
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
    std::vector<MatchResult> allResults;
};

/**
 * @brief 测试用模板文本。
 */
const std::string kDailyTemplate = "TESTTEMPLATE";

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
    CHECK(program.statements[0]->kind() == pcp::script::StatementKind::Define);
    CHECK(program.statements[3]->kind() == pcp::script::StatementKind::For);
    CHECK(program.statements[4]->kind() == pcp::script::StatementKind::While);
    CHECK(program.statements[5]->kind() == pcp::script::StatementKind::Vision);
    CHECK(program.statements[6]->kind() == pcp::script::StatementKind::If);
    CHECK(program.statements[7]->kind() == pcp::script::StatementKind::Vision);
    CHECK(program.statements[8]->kind() == pcp::script::StatementKind::Swipe);
    CHECK(program.statements[9]->kind() == pcp::script::StatementKind::Wait);
    CHECK(program.statements[10]->kind() == pcp::script::StatementKind::Stop);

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
    CHECK(host.matchedPaths[0] == kDailyTemplate);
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
 * @brief 测试多行字符串与文件、目录操作。
 */
void testFilesAndMultilineStrings() {
    FakeHost host(MatchResult{});
    const std::string source =
        "let $str = '''test1\n"
        "test2\n"
        "  test3'''\n"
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
        testFilesAndMultilineStrings();
        testTemplateCodecScale();
    } catch (const std::exception& error) {
        std::cerr << "uncaught exception: " << error.what() << "\n";
        return 2;
    }
    if (gFailures != 0) {
        std::cerr << gFailures << " test(s) failed\n";
        return 1;
    }
    std::cout << "all script tests passed\n";
    return 0;
}
