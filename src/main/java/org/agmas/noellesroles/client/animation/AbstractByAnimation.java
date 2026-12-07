// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.animation;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.world.phys.Vec2;
abstract public class AbstractByAnimation extends AbstractAnimation{
    public interface Callback<T> {
        void onExecute(T param);
    }
    public AbstractByAnimation(AbstractWidget widget, Vec2 end, int duration, Callback<Vec2> callback) {
        super(widget, duration);
        this.end = end;
        this.durationTicks = duration;
        this.callback = callback;
    }
    public AbstractByAnimation(AbstractWidget widget, Vec2 end, int duration) {
        this(widget, end, duration, (Vec2 pos) ->
                {
                    widget.setPosition((int)pos.x + widget.getX(), (int)pos.y + widget.getY());
                });
    }
    abstract protected Vec2 calculateAns(float t);
    protected Vec2 calculateDeltaAns(float t) {
        Vec2 curVec = calculateAns(t);
        float ansX = curVec.x - lastX;
        float ansY = curVec.y - lastY;
        lastX = curVec.x;
        lastY = curVec.y;
        if(isIntErrorFixOpen) {
            deltaErrorX += ansX - (int) ansX;
            deltaErrorY += ansY - (int) ansY;
            if (deltaErrorX > 1) {
                --deltaErrorX;
                ++ansX;
            } else if (deltaErrorX < -1) {
                ++deltaErrorX;
                --ansX;
            }
            if (deltaErrorY > 1) {
                --deltaErrorY;
                ++ansY;
            } else if (deltaErrorY < -1) {
                ++deltaErrorY;
                --ansY;
            }
        }
        return new Vec2(ansX, ansY);
    }
    @Override public void update() {
        callback.onExecute(calculateDeltaAns(progress));
        if(progress >= 1f)
        {
            if(isIntErrorFixOpen)
                callback.onExecute(new Vec2( deltaErrorX > 0.5f ? 1 : deltaErrorX < -0.5f ? -1 : deltaErrorX,
                        deltaErrorY > 0.5f ? 1 : deltaErrorY < -0.5f ? -1 : deltaErrorY));
        }
    }
    public void setCallback(Callback<Vec2> callback) { this.callback = callback; }
    public void openIntErrorFix() { isIntErrorFixOpen = true; }
    public void closeIntErrorFix() { isIntErrorFixOpen = false; }
    protected final Vec2 end;
    protected Callback<Vec2> callback;
    protected boolean isIntErrorFixOpen = true;
    protected float lastX = 0;
    protected float lastY = 0;
    protected float deltaErrorX = 0;
    protected float deltaErrorY = 0;
}
