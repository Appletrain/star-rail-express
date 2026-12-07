// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import java.util.function.Consumer;
public class TickTimer {
    public TickTimer(int endTime, boolean isOneShoot, Consumer<TickTimer> onCompleteCallback) {
        this.delayTime = 0;
        this.endTime = endTime;
        this.isOneShot = isOneShoot;
        this.isShot = false;
        this.isRunning = true;
        this.onCompleteCallback = onCompleteCallback;
    }
    public void tick() {
        if(!isRunning || (isShot && isOneShot))
            return;
        ++delayTime;
        if (delayTime >= endTime) {
            if(onCompleteCallback != null)
                onCompleteCallback.accept(this);
            if (!isShot)
                isShot = true;
            delayTime -= endTime;
        }
    }
    public void reSet(){
        delayTime = 0;
        isShot = false;
    }
    public void setOnCompleteCallback(Consumer<TickTimer> onCompleteCallback) { this.onCompleteCallback = onCompleteCallback; }
    public boolean isShot() { return isShot; }
    public void setOneShot(boolean isOneShoot) { this.isOneShot = isOneShoot; }
    public void setRunning(boolean isRunning) { this.isRunning = isRunning; }
    public void setEndTime(int endTime) { this.endTime = endTime; }
    public boolean isFinished() { return isOneShot && isShot; }
    protected int delayTime;
    protected int endTime;
    protected boolean isOneShot;
    protected boolean isShot;
    protected boolean isRunning;
    protected Consumer<TickTimer> onCompleteCallback;
}
