// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <rime/context.h>
#include <rime/engine.h>
#include <rime/filter.h>
#include <rime/schema.h>
#include <rime/translation.h>

#include <bitset>

#include "jni-utils.h"

namespace trime {

// The dispatcher's engine owns this cache. Two bits per scalar, no candidate
// strings, and only the first encounter with each Han character crosses JNI.
class HanGlyphCoverage {
 public:
  bool Supports(const std::string& text) {
    auto pos = text.begin();
    try {
      while (pos != text.end()) {
        const auto c = utf8::next(pos, text.end());
        if (c == 0xfffd) return false;
        if (!IsHan(c)) continue;
        if (!checked_[c]) {
          auto env = GlobalRef->AttachEnv();
          if (env->ExceptionCheck()) return true;
          const bool supported = env->CallStaticBooleanMethod(
              GlobalRef->Rime, GlobalRef->HasSimplifiedGlyph,
              static_cast<jint>(c));
          if (env->ExceptionCheck()) return true;
          supported_[c] = supported;
          checked_[c] = true;
        }
        if (!supported_[c]) return false;
      }
    } catch (const utf8::exception&) {
      return false;
    }
    return true;
  }

 private:
  // Include BMP and supplementary unified/compatibility ideographs. Leave
  // punctuation, emoji (including ZWJ sequences) and other scripts alone.
  static bool IsHan(uint32_t c) {
    return (c >= 0x3400 && c <= 0x4dbf) || (c >= 0x4e00 && c <= 0x9fff) ||
           (c >= 0xf900 && c <= 0xfaff) || (c >= 0x20000 && c <= 0x2a6df) ||
           (c >= 0x2a700 && c <= 0x2ee5f) || (c >= 0x2f800 && c <= 0x2fa1f) ||
           (c >= 0x30000 && c <= 0x3347f);
  }

  std::bitset<0x33480> checked_, supported_;
};

// Skip unavailable glyphs before Menu assigns indices. The pinned window,
// paging, touch selection, space and learning all see the same native objects.
class DisplayableTranslation final : public rime::CacheTranslation {
 public:
  DisplayableTranslation(rime::an<rime::Translation> source,
                         rime::an<HanGlyphCoverage> coverage)
      : CacheTranslation(std::move(source)), coverage_(std::move(coverage)) {
    Seek();
  }

  bool Next() override { return CacheTranslation::Next() && Seek(); }

 private:
  bool Seek() {
    while (!exhausted()) {
      auto candidate = Peek();
      if (candidate && coverage_->Supports(candidate->text())) return true;
      CacheTranslation::Next();
    }
    return false;
  }

  rime::an<HanGlyphCoverage> coverage_;
};

class SimplifiedGlyphFilter final : public rime::Filter {
 public:
  using Filter::Filter;

  bool AppliesToSegment(rime::Segment*) override {
    const auto& schema = engine_->schema()->schema_id();
    if (schema == "luna_pinyin_simp")
      return engine_->context()->get_option("zh_simp");
    return (schema == "luna_pinyin" || schema == "luna_pinyin_t9") &&
           engine_->context()->get_option("simplification");
  }

  rime::an<rime::Translation> Apply(rime::an<rime::Translation> source,
                                    rime::CandidateList*) override {
    if (!coverage_) coverage_ = rime::New<HanGlyphCoverage>();
    return rime::New<DisplayableTranslation>(std::move(source), coverage_);
  }

 private:
  rime::an<HanGlyphCoverage> coverage_;
};

inline void RegisterGlyphFilter() {
  rime::Registry::instance().Register(
      "xrime_glyph_filter", new rime::Component<SimplifiedGlyphFilter>);
}

}  // namespace trime
