// SPDX-License-Identifier: GPL-3.0-or-later
// Compile with the pinned Rime menu/translation/candidate sources, not a guessed
// host-library private C++ ABI. No engine or application data is opened.
#include "candidate_ranking.h"
#include "repeated_phrase.h"

#include <rime/algo/dynamics.h>

#include <iostream>
#include <set>
#include <stdexcept>

static void require(bool value, const char* message) {
  if (!value) throw std::runtime_error(message);
}

// Reproduce Rime's tick-based update and lookup for consecutive selections.
// Existing high frequency should survive a single accidental selection, but
// two deliberate corrections can temporarily outrank an older habit.
static void testRepeatedPhrases() {
  using trime::RepeatedPhraseBonus;
  const auto score = [](int count, int intervening, bool adjust = true) {
    constexpr int now = 90011;
    const int last = now - intervening - 1;
    double frequency = 0;
    for (int tick = last - count + 1; tick <= last; ++tick)
      frequency = rime::algo::formula_d(1, tick, frequency, tick - 1);
    frequency = rime::algo::formula_d(0, now, frequency, last);
    const auto weight = rime::algo::formula_p(0, double(count) / now, now, frequency);
    return weight + (adjust ? RepeatedPhraseBonus(count, frequency, last, now) : 0);
  };
  require(score(8, 1) > score(1, 0), "An isolated choice overrode a habit");
  // Three old selections, followed much later by one stray tap.
  constexpr int now = 90011;
  double old = 0;
  for (int tick : {now - 202, now - 201, now - 200})
    old = rime::algo::formula_d(1, tick, old, tick - 1);
  old = rime::algo::formula_d(1, now - 1, old, now - 200);
  old = rime::algo::formula_d(0, now, old, now - 1);
  require(score(5, 1) > rime::algo::formula_p(0, 4.0 / now, now, old) +
                             RepeatedPhraseBonus(4, old, now - 1, now),
          "One return to a stale word overrode consecutive selections");
  require(score(8, 2) < score(2, 0), "Two consecutive corrections were ignored");
  require(score(8, 2, false) > score(2, 0, false), "Unadjusted control would also pass");
  require(score(100, 202) < score(2, 0), "An old frequent choice could not be corrected");
  require(score(100, 2) > score(2, 0), "Recent high frequency lost its advantage");
  require(score(2, 2) < score(2, 0), "Recency did not resolve equal frequencies");
  require(score(2, 64) == score(2, 64, false), "Recent choice bonus persisted");
  require(RepeatedPhraseBonus(-2, 2, 9, 10) == 0, "Forgotten word was boosted");
  require(RepeatedPhraseBonus(100, 0.5, 9, 10) == 0, "Stale count was boosted");
  require(RepeatedPhraseBonus(100, 100, 0, 10) == 0, "Static table was boosted");
  require(RepeatedPhraseBonus(2, 2, 11, 10) == 0, "Future tick was boosted");
}

class MetadataCandidate : public rime::SimpleCandidate {
 public:
  explicit MetadataCandidate(size_t identifier)
      : rime::SimpleCandidate("fixture_learning_metadata", identifier, identifier + 4,
                              "phrase-" + std::to_string(identifier),
                              "comment-" + std::to_string(identifier),
                              "preedit-" + std::to_string(identifier)),
        identity(identifier) {
    set_quality(identifier + 0.125);
  }
  const size_t identity;
};

class LazyTranslation : public rime::Translation {
 public:
  explicit LazyTranslation(size_t count) : count_(count) {
    set_exhausted(count == 0);
  }
  bool Next() override {
    if (exhausted()) return false;
    ++next_calls;
    ++cursor_;
    current_.reset();
    set_exhausted(cursor_ == count_);
    return !exhausted();
  }
  rime::an<rime::Candidate> Peek() override {
    if (exhausted()) return nullptr;
    if (!current_) {
      current_ = rime::New<MetadataCandidate>(cursor_);
      ++created;
    }
    return current_;
  }
  size_t created = 0;
  size_t next_calls = 0;

 private:
  const size_t count_;
  size_t cursor_ = 0;
  rime::an<rime::Candidate> current_;
};

static size_t test(size_t count, size_t pinned_index) {
  auto lazy = rime::New<LazyTranslation>(count);
  auto original = rime::New<rime::Menu>();
  original->AddTranslation(lazy);
  const auto window = std::min(count, trime::PinnedTranslation::kWindow);
  auto pinned = rime::New<trime::PinnedTranslation>(
      original, pinned_index < count ? "phrase-" + std::to_string(pinned_index) : "missing-phrase");
  require(original->candidate_count() == window, "Constructor read beyond bounded 144-row prefix");
  require(lazy->created == window, "Constructor materialized the lazy tail");
  require(lazy->next_calls == window, "Constructor traversed more than its prefix");
  auto output = rime::New<rime::Menu>();
  output->AddTranslation(pinned);
  std::set<const rime::Candidate*> pointers;
  for (size_t index = 0; index < count; ++index) {
    size_t expected = index;
    if (pinned_index < window) {
      if (index == 0) expected = pinned_index;
      else if (index <= pinned_index) expected = index - 1;
    }
    auto candidate = output->GetCandidateAt(index);
    auto metadata = rime::As<MetadataCandidate>(candidate);
    require(metadata && metadata->identity == expected, "Reordered candidate has wrong retained identity");
    require(candidate == original->GetCandidateAt(expected), "Candidate objects were reconstructed");
    require(pointers.insert(candidate.get()).second, "An original candidate was duplicated");
    require(candidate->type() == "fixture_learning_metadata", "Learning type metadata changed");
    require(candidate->start() == expected && candidate->end() == expected + 4, "Input range changed");
    require(candidate->quality() == expected + 0.125, "Native quality changed");
    require(candidate->comment() == "comment-" + std::to_string(expected), "Comment changed");
    require(candidate->preedit() == "preedit-" + std::to_string(expected), "Preedit changed");
    if (index < window) require(pinned->indexOf(candidate) == index, "Retained selection maps to wrong display index");
  }
  require(pointers.size() == count, "Reordered menu lost a candidate");
  require(!output->GetCandidateAt(count), "Reordered menu invented a tail candidate");
  require(lazy->created == count, "Tail did not stay lazy until requested");
  require(lazy->next_calls == count, "Tail candidates were skipped or repeated");
  return count;
}

int main() {
  try {
    testRepeatedPhrases();
    size_t checks = 0;
    size_t rows = 0;
    for (size_t count : {0, 1, 2, 143, 144, 145, 1000}) {
      for (size_t pin : {0, 1, 142, 143, 144, 999, 1001}) {
        rows += test(count, pin);
        ++checks;
      }
    }
    std::cout << "{\"passed\":true,\"cases\":" << checks
              << ",\"candidate_objects_checked\":" << rows
              << ",\"window\":" << trime::PinnedTranslation::kWindow
              << ",\"scope\":\"production ranking header with exact pinned Rime menu sources; not APK JNI or device UI\"}\n";
    return 0;
  } catch (const std::exception& failure) {
    std::cerr << failure.what() << '\n';
    return 1;
  }
}
