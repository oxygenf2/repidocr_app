// Standalone regression checks for padded OCR inputs and bounded crops.
// Build with a C++17 compiler and run on the host or Android device.
#include <algorithm>
#include <cassert>
#include <cstdint>
#include <iostream>
#include "../app/src/main/cpp/image_ops.hpp"
#include "../app/src/main/cpp/db_postprocess.hpp"

int main() {
    constexpr uint32_t pad = 0xFF7F7F7Fu;
    const uint32_t source[] = {0xFFFF0000u, 0xFF00FF00u, 0xFF0000FFu,
                               0xFFFFFFFFu, 0xFF000000u, 0xFFFFFF00u};
    std::vector<uint32_t> padded(10, pad);
    repidocr::resizeArgb(source, 3, 2, padded.data(), 3, 2, 5);
    for (int y = 0; y < 2; ++y) {
        for (int x = 0; x < 3; ++x) assert(padded[y * 5 + x] == source[y * 3 + x]);
        for (int x = 3; x < 5; ++x) assert(padded[y * 5 + x] == pad);
    }

    // A capped output crop must still sample the full rectangle.
    std::vector<uint32_t> gradient(100 * 10);
    for (int y = 0; y < 10; ++y)
        for (int x = 0; x < 100; ++x) gradient[y * 100 + x] = 0xFF000000u | (x << 16);
    uint32_t crop[10];
    repidocr::cropRotatedRect(gradient.data(), 100, 10, {50.f, 5.f, 100.f, 10.f, 0.f}, crop, 10, 1);
    assert(repidocr::channelOf(crop[0], 16) == 5);
    assert(repidocr::channelOf(crop[9], 16) == 95);

    // The aligned detector dimensions map boxes back to the source size.
    std::vector<float> prob(64 * 32, 0.f);
    for (int y = 8; y <= 16; ++y)
        for (int x = 10; x <= 30; ++x) prob[y * 64 + x] = 0.9f;
    auto boxes = repidocr::dbPostprocess(prob.data(), 64, 32, 60, 30, 64, 32, 0.2f, 0.3f, 1.5f);
    assert(boxes.size() == 5);
    assert(std::abs(boxes[0] - 18.75f) < 0.01f);
    assert(std::abs(boxes[1] - 11.25f) < 0.01f);
    std::cout << "Native OCR image regressions passed\n";
}
