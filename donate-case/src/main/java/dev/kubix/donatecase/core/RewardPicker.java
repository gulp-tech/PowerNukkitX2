package dev.kubix.donatecase.core;

import java.util.List;
import java.util.Random;

/** Weighted reward roll: chance = weight / totalWeight (weights &lt;= 0 count as 1). */
public final class RewardPicker {
    private RewardPicker() {
    }

    public static Reward pick(List<Reward> rewards, Random random) {
        if (rewards == null || rewards.isEmpty()) return null;
        if (rewards.size() == 1) return rewards.get(0);
        long total = 0;
        for (Reward reward : rewards) total += reward.effectiveWeight();
        double threshold = random.nextDouble() * total;
        for (Reward reward : rewards) {
            threshold -= reward.effectiveWeight();
            if (threshold < 0) return reward;
        }
        return rewards.get(rewards.size() - 1);
    }
}
