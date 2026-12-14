// CTC greedy decoding for PP-OCRv5 recognition + dictionary loading from assets.
// Charset layout: index 0 = CTC blank, 1..dict.size = dictionary lines,
// numClasses-1 = space separator (PaddleOCR convention).
#pragma once

#include <jni.h>
#include <string>
#include <vector>

namespace repidocr {

class Dict {
public:
    bool loadFromAsset(AAssetManager* mgr, const char* assetPath) {
        std::lock_guard<std::mutex> lock(mutex_);
        dict_.clear();
        if (mgr == nullptr) return false;
        AAsset* asset = AAssetManager_open(mgr, assetPath, AASSET_MODE_BUFFER);
        if (asset == nullptr) return false;
        const off_t length = AAsset_getLength(asset);
        std::string data;
        data.resize(static_cast<size_t>(length));
        const int read = AAsset_read(asset, data.data(), static_cast<size_t>(length));
        AAsset_close(asset);
        if (read < 0) return false;
        data.resize(static_cast<size_t>(read));
        parseLines(data);
        return !dict_.empty();
    }

    void clear() {
        std::lock_guard<std::mutex> lock(mutex_);
        dict_.clear();
    }

    size_t size() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return dict_.size();
    }

    // Greedy CTC: collapse repeats, drop blanks, map to dictionary characters.
    // probs: row-major [steps][classes]. validSteps limits decoding to the
    // non-padded region of a width-padded recognition input.
    // Appends UTF-8 text to outText; returns mean confidence of kept characters.
    float decode(const float* probs, int steps, int classes, int validSteps,
                 std::string& outText) const {
        std::lock_guard<std::mutex> lock(mutex_);
        const int last = classes - 1; // space class index
        int prev = -1;
        double scoreSum = 0.0;
        int kept = 0;
        const int limit = std::min(validSteps, steps);
        for (int t = 0; t < limit; ++t) {
            const float* row = probs + static_cast<size_t>(t) * classes;
            int best = 0;
            float bestVal = row[0];
            for (int c = 1; c < classes; ++c) {
                if (row[c] > bestVal) { bestVal = row[c]; best = c; }
            }
            if (best != 0 && best != prev) {
                if (best == last) {
                    outText.push_back(' ');
                } else {
                    const int idx = best - 1;
                    if (idx >= 0 && idx < static_cast<int>(dict_.size())) {
                        outText.append(dict_[idx]);
                        scoreSum += bestVal;
                        ++kept;
                    }
                }
            }
            prev = best;
        }
        return kept > 0 ? static_cast<float>(scoreSum / kept) : 0.f;
    }

private:
    void parseLines(const std::string& data) {
        size_t start = 0;
        while (start <= data.size()) {
            const size_t end = data.find('\n', start);
            const size_t stop = end == std::string::npos ? data.size() : end;
            size_t len = stop - start;
            if (len > 0 && data[start + len - 1] == '\r') --len;
            if (len > 0) dict_.push_back(data.substr(start, len));
            if (end == std::string::npos) break;
            start = end + 1;
        }
    }

    mutable std::mutex mutex_;
    std::vector<std::string> dict_;
};

} // namespace repidocr
