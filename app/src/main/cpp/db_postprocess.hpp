// DBNet post-processing for PP-OCR text detection.
// prob map -> binary mask -> connected components -> per-component score ->
// convex hull -> minimum-area rectangle (rotating calipers) -> unclip expand ->
// boxes mapped back to source-image pixel coordinates.
#pragma once

#include <algorithm>
#include <cmath>
#include <limits>
#include <vector>

#include "image_ops.hpp"

namespace repidocr {

struct Point2f { float x, y; };

// Andrew's monotone chain convex hull; returns hull in CCW order.
inline std::vector<Point2f> convexHull(std::vector<Point2f> pts) {
    const size_t n = pts.size();
    if (n < 3) return pts;
    std::sort(pts.begin(), pts.end(), [](const Point2f& a, const Point2f& b) {
        return a.x < b.x || (a.x == b.x && a.y < b.y);
    });
    std::vector<Point2f> hull(2 * n + 1);
    size_t k = 0;
    auto cross = [](const Point2f& o, const Point2f& a, const Point2f& b) {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
    };
    for (size_t i = 0; i < n; ++i) {
        while (k >= 2 && cross(hull[k - 2], hull[k - 1], pts[i]) <= 0) --k;
        hull[k++] = pts[i];
    }
    for (size_t i = n - 1, t = k + 1; i-- > 0;) {
        while (k >= t && cross(hull[k - 2], hull[k - 1], pts[i]) <= 0) --k;
        hull[k++] = pts[i];
    }
    hull.resize(k ? k - 1 : 0);
    return hull;
}

// Minimum-area enclosing rectangle of a point set.
// The optimal rectangle shares an edge direction with a convex-hull edge,
// so scanning hull edges is exact (within hull granularity).
inline RotatedRect minAreaRect(const std::vector<Point2f>& pts) {
    RotatedRect best;
    if (pts.empty()) return best;
    float minX = pts[0].x, maxX = pts[0].x, minY = pts[0].y, maxY = pts[0].y;
    for (const auto& p : pts) {
        minX = std::min(minX, p.x); maxX = std::max(maxX, p.x);
        minY = std::min(minY, p.y); maxY = std::max(maxY, p.y);
    }
    if (pts.size() < 3) {
        best.cx = (minX + maxX) * 0.5f; best.cy = (minY + maxY) * 0.5f;
        best.w = maxX - minX + 1.f; best.h = maxY - minY + 1.f;
        return best;
    }
    const std::vector<Point2f> hull = convexHull(pts);
    if (hull.size() < 3) {
        best.cx = (minX + maxX) * 0.5f; best.cy = (minY + maxY) * 0.5f;
        best.w = maxX - minX + 1.f; best.h = maxY - minY + 1.f;
        return best;
    }
    float bestArea = std::numeric_limits<float>::max();
    for (size_t i = 0; i < hull.size(); ++i) {
        const Point2f& a = hull[i];
        const Point2f& b = hull[(i + 1) % hull.size()];
        float dx = b.x - a.x, dy = b.y - a.y;
        const float len = std::sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) continue;
        dx /= len; dy /= len;
        // Rotated frame axes: u along the edge, v perpendicular.
        float minU = std::numeric_limits<float>::max(), maxU = -minU;
        float minV = std::numeric_limits<float>::max(), maxV = -minV;
        for (const auto& p : hull) {
            const float u = p.x * dx + p.y * dy;
            const float v = -p.x * dy + p.y * dx;
            minU = std::min(minU, u); maxU = std::max(maxU, u);
            minV = std::min(minV, v); maxV = std::max(maxV, v);
        }
        const float area = (maxU - minU) * (maxV - minV);
        if (area < bestArea) {
            bestArea = area;
            const float cu = (minU + maxU) * 0.5f, cv = (minV + maxV) * 0.5f;
            best.cx = cu * dx - cv * dy;
            best.cy = cu * dy + cv * dx;
            best.w = maxU - minU;
            best.h = maxV - minV;
            best.angle = std::atan2(dy, dx);
            if (best.w < best.h) { // normalize: w is the longer side
                std::swap(best.w, best.h);
                best.angle += static_cast<float>(M_PI) * 0.5f;
            }
            if (best.angle > M_PI * 0.5f) best.angle -= static_cast<float>(M_PI);
            if (best.angle < -M_PI * 0.5f) best.angle += static_cast<float>(M_PI);
        }
    }
    return best;
}

// Full DB post-process.
// prob: sigmoid probability map, probW x probH (row-major).
// srcW/srcH: original image; detW/detH: network input size used for prob map.
// Returns flat boxes: 5 floats per box (cx, cy, w, h, angle) in source pixels.
inline std::vector<float> dbPostprocess(const float* prob, int probW, int probH,
                                        int srcW, int srcH,
                                        int detW, int detH,
                                        float binThresh, float boxThresh,
                                        float unclipRatio) {
    std::vector<float> out;
    if (probW <= 2 || probH <= 2 || srcW <= 0 || srcH <= 0) return out;
    const int total = probW * probH;
    std::vector<uint8_t> mask(total, 0);
    for (int i = 0; i < total; ++i) mask[i] = prob[i] > binThresh ? 1 : 0;

    const float ratioX = static_cast<float>(srcW) / detW;
    const float ratioY = static_cast<float>(srcH) / detH;

    std::vector<int> label(total, -1);
    std::vector<int> stack;
    stack.reserve(1024);
    int compIndex = 0;
    std::vector<Point2f> comp;
    comp.reserve(4096);
    for (int start = 0; start < total; ++start) {
        if (!mask[start] || label[start] != -1) continue;
        comp.clear();
        stack.clear();
        stack.push_back(start);
        label[start] = compIndex;
        while (!stack.empty()) {
            const int idx = stack.back();
            stack.pop_back();
            const int y = idx / probW, x = idx % probW;
            comp.push_back({static_cast<float>(x), static_cast<float>(y)});
            // DB masks can break diagonally across anti-aliased characters.
            // Eight-connectivity keeps one text line together instead of
            // discarding its small character fragments independently.
            for (int dY = -1; dY <= 1; ++dY) {
                for (int dX = -1; dX <= 1; ++dX) {
                    if (dX == 0 && dY == 0) continue;
                    const int nX = x + dX;
                    const int nY = y + dY;
                    if (nX < 0 || nX >= probW || nY < 0 || nY >= probH) continue;
                    const int nIdx = nY * probW + nX;
                    if (mask[nIdx] && label[nIdx] == -1) {
                        label[nIdx] = compIndex;
                        stack.push_back(nIdx);
                    }
                }
            }
        }
        ++compIndex;

        // Component score: mean probability over its pixels.
        float scoreSum = 0.f;
        for (const auto& p : comp)
            scoreSum += prob[static_cast<int>(p.y) * probW + static_cast<int>(p.x)];
        const float score = scoreSum / static_cast<float>(comp.size());
        if (score < boxThresh || comp.size() < 8) continue;

        RotatedRect rect = minAreaRect(comp);
        if (rect.w < 3.f || rect.h < 3.f) continue;

        // Unclip (DB): offset = area * unclipRatio / perimeter; expand both dims.
        const float area = rect.w * rect.h;
        const float perimeter = 2.f * (rect.w + rect.h);
        const float offset = area * unclipRatio / std::max(perimeter, 1e-3f);
        rect.w += 2.f * offset;
        rect.h += 2.f * offset;
        if (rect.w < 4.f || rect.h < 4.f) continue;
        if (rect.w > 4.f * srcW || rect.h > 4.f * srcH) continue;

        // Map back to source coordinates. The ratio already includes the /32
        // rounding of the network input, so no separate pad-strip handling.
        rect.cx *= ratioX;
        rect.cy *= ratioY;
        rect.w *= ratioX;
        rect.h *= ratioY;
        rect.cx = std::clamp(rect.cx, 0.f, static_cast<float>(srcW));
        rect.cy = std::clamp(rect.cy, 0.f, static_cast<float>(srcH));

        out.push_back(rect.cx);
        out.push_back(rect.cy);
        out.push_back(rect.w);
        out.push_back(rect.h);
        out.push_back(rect.angle);
    }
    return out;
}

} // namespace repidocr
