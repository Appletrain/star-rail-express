// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.animation;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.world.phys.Vec2;
public class BezierAnimation extends AbstractByAnimation {
    public static class Builder {
        public Builder(AbstractWidget widget, Vec2 end, int durationTicks) {
            this.widget = widget;
            control1 = new Vec2(end.x * 0.1f,end.y * 0.1f);
            control2 = new Vec2(end.x * 0.9f, end.y * 0.9f);
            this.end = end;
            this.durationTicks = durationTicks;
            callback =
                    (Vec2 pos) ->
                    {
                        widget.setPosition((int)pos.x + widget.getX(), (int)pos.y + widget.getY());
                    };
        }
        public Builder setControl1(Vec2 control1) {
            this.control1 = control1;
            return this;
        }
        public Builder setControl2(Vec2 control2) {
            this.control2 = control2;
            return this;
        }
        public Builder setControl(Vec2 control1, Vec2 control2) {
            this.control1 = control1;
            this.control2 = control2;
            return this;
        }
        public Builder setCallback(Callback<Vec2> callback) {
            this.callback = callback;
            return this;
        }
        public Builder setIntErrorFix(boolean isIntErrorFixOpen) {
            this.isIntErrorFixOpen = isIntErrorFixOpen;
            return this;
        }
        public BezierAnimation build() {
            BezierAnimation animation = new BezierAnimation(widget, control1, control2, end, durationTicks, callback);
            if (isIntErrorFixOpen) { animation.openIntErrorFix(); }
            else
                animation.closeIntErrorFix();
            return animation;
        }
        protected AbstractWidget widget;
        protected Vec2 control1, control2;
        protected Vec2 end;
        protected int durationTicks;
        protected Callback<Vec2> callback;
        protected boolean isIntErrorFixOpen = true;
    }
    public static Builder builder(AbstractWidget widget, Vec2 end, int durationTicks) {
        return new Builder(widget, end, durationTicks);
    }
    public BezierAnimation(AbstractWidget widget, Vec2 control1, Vec2 control2, Vec2 end, int duration, Callback<Vec2> callback) {
        super(widget, end, duration, callback);
        this.control1 = control1;
        this.control2 = control2;
    }
    public BezierAnimation(AbstractWidget widget, Vec2 control1, Vec2 control2, Vec2 end, int duration) {
        super(widget, end, duration);
        this.control1 = control1;
        this.control2 = control2;
    }
    public BezierAnimation(AbstractWidget widget, Vec2 end, int duration) {
        this(widget, new Vec2(end.x * 0.1f,end.y * 0.1f),new Vec2(end.x * 0.9f, end.y * 0.9f), end, duration);
    }
    public BezierAnimation(AbstractWidget widget, Vec2 end, int duration, Callback<Vec2> callback) {
        this(widget, new Vec2(end.x * 0.1f,end.y * 0.1f),new Vec2(end.x * 0.9f, end.y * 0.9f), end, duration, callback);
    }
    @Override protected Vec2 calculateAns(float t) {
        float u = 1 - t;
        float tt = t * t;
        float uu = u * u;
        float uuu = uu * u;
        float ttt = tt * t;
        float x = uuu * 0  +
                3 * uu * t * control1.x +
                3 * u * tt * control2.x +
                ttt * end.x;
        float y = uuu * 0  +
                3 * uu * t * control1.y +
                3 * u * tt * control2.y +
                ttt * end.y;
        return new Vec2(x, y);
    }
    private final Vec2 control1, control2;
}
