// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.api.registry.RoleAssets;
import net.minecraft.resources.ResourceLocation;
import io.wifi.starrailexpress.client.PostProcessor;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import java.util.function.BooleanSupplier;
@Environment(EnvType.CLIENT)
public class OtherworldShader {
    private static final ResourceLocation OTHERWORLD = ResourceLocation.parse("noellesroles:otherworld");
    public static OtherworldShader instance = new OtherworldShader();
    private PostProcessor m_post;
    private float otherworldStrength = 0.0f;
    private float totalTime = 0.0f;
    private float transitionFlash = 0.0f;
    private boolean wasActive = false;
    private static final float FADE_IN_SPEED = 0.02f;
    private static final float FADE_OUT_SPEED = 0.04f;
    public void initPostProcessor() {
        if (m_post != null) return;
        m_post = new PostProcessor();
        initOtherworldPostProcess();
    }
    public void resize(int w, int h) {
        if (m_post == null) return;
        m_post.resize(w, h);
    }
    private boolean processPlayer(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }
    public static boolean isAnyOtherworldActive() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        if (mc.player.hasEffect(ModEffects.OTHERWORLD_AURA)) return true;
        MaChenXuPlayerComponent localComp = getLocalMaChenXuComponent();
        return localComp != null && localComp.otherworldActive;
    }
    public static MaChenXuPlayerComponent getLocalMaChenXuComponent() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || SREClient.gameComponent == null) return null;
        if (SREClient.gameComponent.isRole(mc.player, ModRoles.MA_CHEN_XU)) {
            return MaChenXuPlayerComponent.KEY.getNullable(mc.player);
        }
        return null;
    }
    private void initOtherworldPostProcess() {
        Minecraft mc = Minecraft.getInstance();
        m_post.addSinglePassEntry("otherworld", pass -> processPlayer(mc.player, () -> {
            boolean isActive = RoleAssets.usesShader(ModRoles.MA_CHEN_XU_ID, OTHERWORLD) && isAnyOtherworldActive();
            MaChenXuPlayerComponent localComp = getLocalMaChenXuComponent();
            totalTime += 0.016f;
            if (isActive && !wasActive) { transitionFlash = 1.5f; }
            wasActive = isActive;
            if (transitionFlash > 0) { transitionFlash = Math.max(0, transitionFlash - 0.03f); }
            if (isActive) {
                otherworldStrength = Math.min(1.0f, otherworldStrength + FADE_IN_SPEED);
            } else { otherworldStrength = Math.max(0.0f, otherworldStrength - FADE_OUT_SPEED); }
            if (otherworldStrength <= 0.01f) return false;
            var effect = pass.getEffect();
            if (effect == null) return false;
            float finalStrength = otherworldStrength;
            if (localComp != null && localComp.otherworldActive) { finalStrength *= 0.3f; }
            finalStrength = Math.min(2.0f, finalStrength + transitionFlash);
            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) { strengthUniform.set(finalStrength); }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) { timeUniform.set(totalTime); }
            var pulseUniform = effect.safeGetUniform("PulsePhase");
            if (pulseUniform != null) { pulseUniform.set((totalTime % 30.0f) / 30.0f); }
            return true;
        }));
    }
    public void renderPostProcess(float partialTicks) {
        if (m_post == null) return;
        m_post.render(partialTicks);
    }
    public void reset() {
        otherworldStrength = 0.0f;
        totalTime = 0.0f;
        transitionFlash = 0.0f;
        wasActive = false;
    }
}
