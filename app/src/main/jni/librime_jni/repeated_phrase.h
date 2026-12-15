// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <algorithm>
#include <cstdint>

namespace trime {

// Rime's present_tick is the next commit number. The persisted count can
// include old or imported entries, so also require evidence beyond one fresh
// commit in Rime's decayed frequency. No extra text or timestamps are stored.
inline double RepeatedPhraseBonus(int commits, double decayed_frequency,
                                  std::uint64_t last_tick,
                                  std::uint64_t present_tick) noexcept {
  if (commits < 2 || !(decayed_frequency > 1.0) || last_tick == 0 ||
      last_tick >= present_tick)
    return 0.0;

  const auto age = present_tick - last_tick - 1;
  constexpr double kWindow = 64.0;
  if (age >= kWindow) return 0.0;

  // A second recent choice can overtake several older homophones. Front-load
  // the first eight commits, then fade back to native frequency by 64.
  // For an established record, discount a lone return after a long gap:
  // require two prior uses' worth of remaining frequency for the full bonus.
  const double prior = std::min(2, commits - 1);
  const double evidence = std::min(1.0, (decayed_frequency - 1.0) / prior);
  return 0.08 * evidence * (1.0 - age / kWindow) / (1.0 + age / 8.0);
}

}  // namespace trime
