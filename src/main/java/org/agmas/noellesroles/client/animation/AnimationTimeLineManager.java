// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.animation;
import org.agmas.noellesroles.utils.Pair;
import java.util.ArrayList;
import java.util.List;
public class AnimationTimeLineManager {
    public static class Builder {
        public Builder addAnimation(Float time, AbstractAnimation animation) {
            animations.add(new Pair<>(time, animation));
            return this;
        }
        public Builder addAnimations(List<Pair<Float, AbstractAnimation>> addAnimations) {
            animations.addAll(addAnimations);
            return this;
        }
        public AnimationTimeLineManager build() {
            animations.sort((o1, o2) -> o1.first.compareTo(o2.first));
            return new AnimationTimeLineManager(animations);
        }
        private final List<Pair<Float, AbstractAnimation>> animations = new ArrayList<>();
    }
    public static Builder builder() { return new Builder(); }
    protected AnimationTimeLineManager(List<Pair<Float, AbstractAnimation>> animations) { this.animations = animations; }
    public void renderUpdate(float delta) {
        if (isFinished || curAnimationIdx >= animations.size() || animations.getLast().second.isFinished) {
            isFinished = true;
            return;
        }
        deltaTime += delta / 10.f;
        for (int i = curAnimationIdx; i < animations.size(); ++i) {
            Pair<Float, AbstractAnimation> animation = animations.get(i);
            if (deltaTime >= animation.first) {
                animation.second.renderUpdate(delta);
                if (i == curAnimationIdx && animation.second.isFinished()) { ++curAnimationIdx; }
            } else { break; }
        }
    }
    public boolean isFinished() { return isFinished; }
    private final List<Pair<Float, AbstractAnimation>> animations;
    private float deltaTime = 0;
    private int curAnimationIdx = 0;
    private boolean isFinished = false;
}
