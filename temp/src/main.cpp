/**
 * PCP ToolKit — temp 调试工具
 *
 * @file main.cpp
 * @brief 命令行入口：图片模板文本的编码、解码与匹配评分。
 *
 * 用法：
 *   pcpimg encode <图片> [--threshold 0.82] [--out 文本路径] [--trace]
 *   pcpimg decode <文本路径> <图片> [--out 图片路径]
 *   pcpimg score <图片A> <图片B>
 */
#include <cstdio>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <sstream>
#include <string>
#include <vector>

#include "codec.h"
#include "image_io.h"

namespace fs = std::filesystem;

namespace {

/**
 * @brief 把宽字符串转成 UTF-8 字符串，便于打印。
 * @param w 宽字符串。
 * @return UTF-8 字符串。
 */
std::string narrow(const std::wstring& w) {
    std::string out;
    out.reserve(w.size());
    for (wchar_t c : w) {
        const std::uint32_t v = static_cast<std::uint32_t>(c);
        if (v < 0x80) {
            out.push_back(static_cast<char>(v));
        } else if (v < 0x800) {
            out.push_back(static_cast<char>(0xC0 | (v >> 6)));
            out.push_back(static_cast<char>(0x80 | (v & 0x3F)));
        } else {
            out.push_back(static_cast<char>(0xE0 | (v >> 12)));
            out.push_back(static_cast<char>(0x80 | ((v >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (v & 0x3F)));
        }
    }
    return out;
}

/**
 * @brief 读取整个文本文件。
 * @param path 文件路径。
 * @return 文本内容。
 */
std::string readText(const fs::path& path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) throw std::runtime_error("cannot open text file");
    std::ostringstream buffer;
    buffer << in.rdbuf();
    return buffer.str();
}

/**
 * @brief 去掉首尾空白。
 * @param text 文本。
 * @return 去掉空白后的文本。
 */
std::string trim(const std::string& text) {
    size_t begin = 0, end = text.size();
    while (begin < end && std::isspace(static_cast<unsigned char>(text[begin]))) ++begin;
    while (end > begin && std::isspace(static_cast<unsigned char>(text[end - 1]))) --end;
    return text.substr(begin, end - begin);
}

/**
 * @brief 按参数打印用法。
 */
void usage() {
    std::cout <<
        "pcpimg - PCP 图片模板调试工具\n"
        "  pcpimg encode <图片> [--threshold 0.82] [--out 文本路径] [--trace]\n"
        "  pcpimg decode <文本路径> <图片> [--out 图片路径]\n"
        "  pcpimg score <图片A> <图片B>\n";
}

/**
 * @brief 编码：图片转模板文本。
 * @param args 参数表。
 * @return 进程退出码。
 */
int runEncode(const std::vector<std::wstring>& args) {
    if (args.empty()) {
        usage();
        return 2;
    }
    const fs::path imagePath(args[0]);
    double threshold = 0.82;
    fs::path outPath = imagePath.parent_path() / (imagePath.stem().wstring() + L".template.txt");
    bool trace = false;
    for (size_t i = 1; i < args.size(); ++i) {
        const std::wstring& a = args[i];
        if (a == L"--threshold" && i + 1 < args.size()) {
            threshold = _wtof(args[++i].c_str());
        } else if (a == L"--out" && i + 1 < args.size()) {
            outPath = fs::path(args[++i]);
        } else if (a == L"--trace") {
            trace = true;
        }
    }

    const pcpimg::Rgba image = pcpimg::loadImage(imagePath.wstring());
    std::vector<pcpimg::Candidate> candidates;
    const pcpimg::Candidate best =
        pcpimg::encodeTemplate(image, threshold, trace ? &candidates : nullptr);

    if (trace) {
        std::cout << "side  levels  chars   score\n";
        for (const auto& c : candidates) {
            char line[128];
            std::snprintf(line, sizeof(line), "%4d  %6d  %5zu  %.4f\n",
                          c.side, c.levels, c.bytes, c.score);
            std::cout << line;
        }
        std::cout << '\n';
    }

    std::ofstream out(outPath, std::ios::binary);
    if (!out) {
        std::cerr << "无法写入：" << narrow(outPath.wstring()) << "\n";
        return 1;
    }
    out << best.text;
    out.close();

    std::cout << "图片：" << narrow(imagePath.wstring()) << " (" << image.w << "x" << image.h << ")\n";
    std::cout << "尺寸：" << best.side << "  灰度级数：" << best.levels
              << "  评分：" << best.score << "  文本长度：" << best.bytes << "\n";
    if (best.score < threshold) {
        std::cout << "注意：没有任何候选达到阈值 " << threshold << "，下面给出评分最高的候选\n";
    }
    std::cout << "文本已写入：" << narrow(outPath.wstring()) << "\n\n";
    std::cout << best.text << "\n";
    return 0;
}

/**
 * @brief 解码：模板文本还原成图片并与原图比较评分。
 * @param args 参数表。
 * @return 进程退出码。
 */
int runDecode(const std::vector<std::wstring>& args) {
    if (args.size() < 2) {
        usage();
        return 2;
    }
    const fs::path textPath(args[0]);
    const fs::path imagePath(args[1]);
    fs::path outPath = imagePath.parent_path() / (imagePath.stem().wstring() + L".decoded.png");
    for (size_t i = 2; i < args.size(); ++i) {
        if (args[i] == L"--out" && i + 1 < args.size()) outPath = fs::path(args[++i]);
    }

    const std::string text = trim(readText(textPath));
    const pcpimg::Rgba decoded = pcpimg::decodeTemplate(text);
    const pcpimg::Rgba image = pcpimg::loadImage(imagePath.wstring());
    const double score = pcpimg::similarity(pcpimg::detail::toGray(image),
                                            pcpimg::detail::toGray(decoded));
    pcpimg::savePng(outPath.wstring(), decoded);

    std::cout << "文本长度：" << text.size() << "  解码尺寸：" << decoded.w << "x" << decoded.h
              << "\n";
    std::cout << "匹配评分：" << score << "\n";
    std::cout << "解码图片已写入：" << narrow(outPath.wstring()) << "\n";
    return 0;
}

/**
 * @brief 直接比较两张图片的评分。
 * @param args 参数表。
 * @return 进程退出码。
 */
int runScore(const std::vector<std::wstring>& args) {
    if (args.size() < 2) {
        usage();
        return 2;
    }
    const pcpimg::Rgba a = pcpimg::loadImage(args[0]);
    const pcpimg::Rgba b = pcpimg::loadImage(args[1]);
    if (a.w != b.w || a.h != b.h) {
        std::cerr << "两张图片尺寸不同：" << a.w << "x" << a.h << " / " << b.w << "x" << b.h << "\n";
        return 1;
    }
    const double score = pcpimg::similarity(pcpimg::detail::toGray(a), pcpimg::detail::toGray(b));
    std::cout << "匹配评分：" << score << "\n";
    return 0;
}

}  // namespace

/**
 * @brief 命令行入口。
 * @param argc 参数个数。
 * @param argv 参数表（宽字符）。
 * @return 进程退出码。
 */
int wmain(int argc, wchar_t** argv) {
    try {
        if (argc < 2) {
            usage();
            return 2;
        }
        const std::wstring mode(argv[1]);
        std::vector<std::wstring> rest(argv + 2, argv + argc);
        if (mode == L"encode") return runEncode(rest);
        if (mode == L"decode") return runDecode(rest);
        if (mode == L"score") return runScore(rest);
        usage();
        return 2;
    } catch (const std::exception& e) {
        std::cerr << "错误：" << e.what() << "\n";
        return 1;
    }
}
