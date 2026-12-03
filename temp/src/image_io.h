/**
 * PCP ToolKit — temp 调试工具
 *
 * @file image_io.h
 * @brief 图像读写（Windows GDI+）。
 */
#pragma once

#include <cstdint>
#include <string>
#include <vector>

namespace pcpimg {

/**
 * @brief RGBA 图像，像素按 0xAARRGGBB 存储，与 PCP 的 RgbaImage 一致。
 */
struct Rgba {
    int w = 0;
    int h = 0;
    std::vector<std::uint32_t> px;
};

/**
 * @brief 读取图片（PNG / JPG / BMP 等 GDI+ 支持的格式）。
 * @param path 文件路径。
 * @return 图像。
 * @throw std::runtime_error 读取失败时抛出。
 */
Rgba loadImage(const std::wstring& path);

/**
 * @brief 写出 PNG 图片。
 * @param path 输出路径。
 * @param img 图像。
 * @throw std::runtime_error 写出失败时抛出。
 */
void savePng(const std::wstring& path, const Rgba& img);

}  // namespace pcpimg
