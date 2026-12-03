/**
 * PCP ToolKit — temp 调试工具
 *
 * @file image_io.cpp
 * @brief 用 GDI+ 加载与保存图片。
 */
#include "image_io.h"

#include <stdexcept>

#include <windows.h>
#include <gdiplus.h>

namespace pcpimg {

namespace {

/**
 * @brief 查询 GDI+ 编码器的 CLSID。
 * @param mime 编码器的 MIME 类型。
 * @param id 输出：编码器 CLSID。
 * @return 找到返回 true。
 */
bool encoderClsid(const WCHAR* mime, CLSID* id) {
    UINT count = 0;
    UINT size = 0;
    Gdiplus::GetImageEncodersSize(&count, &size);
    if (size == 0) return false;
    std::vector<BYTE> buffer(size);
    auto* codecs = reinterpret_cast<Gdiplus::ImageCodecInfo*>(buffer.data());
    Gdiplus::GetImageEncoders(count, size, codecs);
    for (UINT i = 0; i < count; ++i) {
        if (wcscmp(codecs[i].MimeType, mime) == 0) {
            *id = codecs[i].Clsid;
            return true;
        }
    }
    return false;
}

/**
 * @brief 保证 GDI+ 在进程内只初始化一次。
 */
struct GdiPlusScope {
    ULONG_PTR token = 0;
    GdiPlusScope() {
        Gdiplus::GdiplusStartupInput input;
        Gdiplus::GdiplusStartup(&token, &input, nullptr);
    }
    ~GdiPlusScope() { Gdiplus::GdiplusShutdown(token); }
};

GdiPlusScope& gdiPlus() {
    static GdiPlusScope scope;
    return scope;
}

}  // namespace

Rgba loadImage(const std::wstring& path) {
    gdiPlus();
    Gdiplus::Bitmap bitmap(path.c_str(), FALSE);
    if (bitmap.GetLastStatus() != Gdiplus::Ok) {
        throw std::runtime_error("cannot open image");
    }
    const int w = static_cast<int>(bitmap.GetWidth());
    const int h = static_cast<int>(bitmap.GetHeight());
    if (w <= 0 || h <= 0) throw std::runtime_error("empty image");

    Gdiplus::Rect rect(0, 0, w, h);
    Gdiplus::BitmapData data{};
    if (bitmap.LockBits(&rect, Gdiplus::ImageLockModeRead, PixelFormat32bppARGB, &data) !=
        Gdiplus::Ok) {
        throw std::runtime_error("cannot read pixels");
    }

    Rgba out;
    out.w = w;
    out.h = h;
    out.px.resize(static_cast<size_t>(w) * h);
    const auto* src = static_cast<const std::uint8_t*>(data.Scan0);
    for (int y = 0; y < h; ++y) {
        const auto* row = reinterpret_cast<const std::uint32_t*>(src + y * data.Stride);
        for (int x = 0; x < w; ++x) out.px[static_cast<size_t>(y) * w + x] = row[x];
    }
    bitmap.UnlockBits(&data);
    return out;
}

void savePng(const std::wstring& path, const Rgba& img) {
    gdiPlus();
    Gdiplus::Bitmap bitmap(img.w, img.h, PixelFormat32bppARGB);
    Gdiplus::Rect rect(0, 0, img.w, img.h);
    Gdiplus::BitmapData data{};
    if (bitmap.LockBits(&rect, Gdiplus::ImageLockModeWrite, PixelFormat32bppARGB, &data) !=
        Gdiplus::Ok) {
        throw std::runtime_error("cannot write pixels");
    }
    auto* dst = static_cast<std::uint8_t*>(data.Scan0);
    for (int y = 0; y < img.h; ++y) {
        auto* row = reinterpret_cast<std::uint32_t*>(dst + y * data.Stride);
        for (int x = 0; x < img.w; ++x) row[x] = img.px[static_cast<size_t>(y) * img.w + x];
    }
    bitmap.UnlockBits(&data);

    CLSID png{};
    if (!encoderClsid(L"image/png", &png) ||
        bitmap.Save(path.c_str(), &png, nullptr) != Gdiplus::Ok) {
        throw std::runtime_error("cannot save png");
    }
}

}  // namespace pcpimg
