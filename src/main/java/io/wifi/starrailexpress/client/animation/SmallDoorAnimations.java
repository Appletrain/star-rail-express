// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.animation;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;
public class SmallDoorAnimations {
  public static final AnimationDefinition OPEN = AnimationDefinition.Builder.withLength(1f).addAnimation("Door",
          new AnimationChannel(AnimationChannel.Targets.POSITION, new Keyframe(0.1f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO), new Keyframe(0.7f, KeyframeAnimations.posVec(14f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO))).build();
  public static final AnimationDefinition CLOSE = AnimationDefinition.Builder.withLength(1f).addAnimation("Door",
          new AnimationChannel(AnimationChannel.Targets.POSITION, new Keyframe(0.1f, KeyframeAnimations.posVec(14f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO), new Keyframe(0.7f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO))).build();
  public static final AnimationDefinition UP_OPEN = AnimationDefinition.Builder.withLength(1f).addAnimation("UpDoor",
          new AnimationChannel(AnimationChannel.Targets.POSITION, new Keyframe(0.1f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO), new Keyframe(0.7f, KeyframeAnimations.posVec(0f, 30f, 0f),
                  Interpolations.EASE_OUT_EXPO))).build();
  public static final AnimationDefinition UP_CLOSE = AnimationDefinition.Builder.withLength(1f).addAnimation("UpDoor",
          new AnimationChannel(AnimationChannel.Targets.POSITION, new Keyframe(0.1f, KeyframeAnimations.posVec(0f, 30f, 0f),
                  Interpolations.EASE_OUT_EXPO), new Keyframe(0.7f, KeyframeAnimations.posVec(0f, 0f, 0f),
                  Interpolations.EASE_OUT_EXPO))).build();
  public static final AnimationDefinition PLANE_OPEN;
  public static final AnimationDefinition PLANE_CLOSE;
  static {
    int keyframeCount = 16;
    float duration = 0.6f;
    float startX = 0f, startZ = 0f;
    float endX = 14f, endZ = 9f;
    List<Keyframe> openKeyframes = new ArrayList<>();
    for (int i = 0; i < keyframeCount; i++) {
      float t = i / (float) (keyframeCount - 1);
      float angle = (float) (Math.PI / 2 * t);
      float x = startX + (endX - startX) * (float) (1 - Math.cos(angle));
      float z = startZ + (endZ - startZ) * (float) Math.sin(angle);
      Vector3f pos = KeyframeAnimations.posVec(x, 0f, z);
      float time = i * (duration / (keyframeCount - 1));
      openKeyframes.add(new Keyframe(time, pos, Interpolations.LINEAR));
    }
    List<Keyframe> closeKeyframes = new ArrayList<>();
    for (int i = keyframeCount - 1; i >= 0; i--) {
      Keyframe kf = openKeyframes.get(i);
      float time = (keyframeCount - 1 - i) * (duration / (keyframeCount - 1));
      closeKeyframes.add(new Keyframe(time, kf.target(), Interpolations.LINEAR));
    }
    AnimationDefinition.Builder openBuilder = AnimationDefinition.Builder.withLength(duration);
    AnimationDefinition.Builder closeBuilder = AnimationDefinition.Builder.withLength(duration);
    openBuilder.addAnimation("PlaneDoor",
        new AnimationChannel(AnimationChannel.Targets.POSITION, openKeyframes.toArray(new Keyframe[0])));
    closeBuilder.addAnimation("PlaneDoor",
        new AnimationChannel(AnimationChannel.Targets.POSITION, closeKeyframes.toArray(new Keyframe[0])));
    PLANE_OPEN = openBuilder.build();
    PLANE_CLOSE = closeBuilder.build();
  }
}
