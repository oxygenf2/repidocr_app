// Image primitives for OCR pre/post-processing: bilinear resize and rotated-rect
// crop over ARGB_8888 pixel buffers (Android Bitmap.getPixels layout, i.e. 0xAARRGGBB).
#pragma once

#include <cmath>
#include <cstdint>
#include <vector>

namespace repidocr {

struct RotatedRect {
    float cx = 0.f, cy = 0.f; // center, source-image pixel coordinates
    float w = 0.f, h = 0.f;   // full width/height of the rect
    float angle = 0.f;        // radians, CCW, applied around the center
};

inline uint8_t channelOf(uint32_t pixel, int shift) {
    return static_cast<uint8_t>((pixel >> shift) & 0xFF);
}

// Bilinear sample at fractional source coordinates; clamps to the border.
inline void sampleBilinear(const uint32_t* src, int w, int h, float x, float y, uint8_t out[3]) {
    if (x < 0) x = 0;
    if (y < 0) y = 0;
    if (x > w - 1) x = static_cast<float>(w - 1);
    if (y > h - 1) y = static_cast<float>(h - 1);
    const int x0 = static_cast<int>(x), y0 = static_cast<int>(y);
    const int x1 = x0 + 1 < w ? x0 + 1 : w - 1;
    const int y1 = y0 + 1 < h ? y0 + 1 : h - 1;
    const float fx = x - x0, fy = y - y0;
    const uint32_t p00 = src[y0 * w + x0], p10 = src[y0 * w + x1];
    const uint32_t p01 = src[y1 * w + x0], p11 = src[y1 * w + x1];
    for (int c = 0; c < 3; ++c) {
        const int shift = 16 - 8 * c; // R=16, G=8, B=0
        const float v00 = static_cast<float>(channelOf(p00, shift));
        const float v10 = static_cast<float>(channelOf(p10, shift));
        const float v01 = static_cast<float>(channelOf(p01, shift));
        const float v11 = static_cast<float>(channelOf(p11, shift));
        const float top = v00 + (v10 - v00) * fx;
        const float bottom = v01 + (v11 - v01) * fx;
        out[c] = static_cast<uint8_t>(top + (bottom - top) * fy + 0.5f);
    }
}

// Resize into a canvas; dstStride is the canvas width, including right padding.
inline void resizeArgb(const uint32_t* src, int srcW, int srcH,
                       uint32_t* dst, int dstW, int dstH, int dstStride = 0) {
    if (dstW <= 0 || dstH <= 0) return;
    if (dstStride == 0) dstStride = dstW;
    const float sx = static_cast<float>(srcW) / dstW;
    const float sy = static_cast<float>(srcH) / dstH;
    for (int y = 0; y < dstH; ++y) {
        const float fy = (y + 0.5f) * sy - 0.5f;
        for (int x = 0; x < dstW; ++x) {
            const float fx = (x + 0.5f) * sx - 0.5f;
            uint8_t rgb[3];
            sampleBilinear(src, srcW, srcH, fx, fy, rgb);
            dst[y * dstStride + x] = 0xFF000000u |
                    (static_cast<uint32_t>(rgb[0]) << 16) |
                    (static_cast<uint32_t>(rgb[1]) << 8) |
                    static_cast<uint32_t>(rgb[2]);
        }
    }
}

// Sample a rotated rectangle from the source image into a tightly packed
// dst buffer of size (rectW x rectH). rectW/rectH are the un-rotated extents.
inline void cropRotatedRect(const uint32_t* src, int srcW, int srcH,
                            const RotatedRect& rect,
                            uint32_t* dst, int rectW, int rectH) {
    const float cosA = std::cos(rect.angle), sinA = std::sin(rect.angle);
    // Half extents in rect space; rect space origin = rect top-left corner.
    const float halfW = rect.w * 0.5f, halfH = rect.h * 0.5f;
    // Rect-space x axis maps to (cosA, sinA) in image space; y axis to (-sinA, cosA).
    const float originX = rect.cx - cosA * halfW + sinA * halfH;
    const float originY = rect.cy - sinA * halfW - cosA * halfH;
    for (int y = 0; y < rectH; ++y) {
        for (int x = 0; x < rectW; ++x) {
            const float u = (static_cast<float>(x) + 0.5f) * rect.w / rectW;
            const float v = (static_cast<float>(y) + 0.5f) * rect.h / rectH;
            const float sx = originX + cosA * u - sinA * v;
            const float sy = originY + sinA * u + cosA * v;
            uint8_t rgb[3];
            sampleBilinear(src, srcW, srcH, sx, sy, rgb);
            dst[y * rectW + x] = 0xFF000000u |
                    (static_cast<uint32_t>(rgb[0]) << 16) |
                    (static_cast<uint32_t>(rgb[1]) << 8) |
                    static_cast<uint32_t>(rgb[2]);
        }
    }
}

} // namespace repidocr
