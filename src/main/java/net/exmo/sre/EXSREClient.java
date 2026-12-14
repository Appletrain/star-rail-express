// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
public class EXSREClient {
    public static File CONFIG_PATH = new File(FabricLoader.getInstance().getConfigDir() + "/sre");
    public static final Path BackgroundTexture = Paths.get(CONFIG_PATH + "/background.png");
    public static final Path GAME_VIDEO_DIR = FabricLoader.getInstance().getGameDir().resolve("video");
    public static final int INSTINCT_NIGHT_VISION_DURATION_TICKS = 400;
    public static MobEffectInstance night_vision_cache_ = new MobEffectInstance(
            MobEffects.NIGHT_VISION, INSTINCT_NIGHT_VISION_DURATION_TICKS, 0, false, false, false);
    public InputStream getBackgroundImage() {
        ResourceLocation loc = SRE.id("textures/gui/background.png");
        return Thread.currentThread().getContextClassLoader().getResourceAsStream("assets/" + loc.getNamespace() + "/" + loc.getPath());
    }
    public void onInitializeClient() {
        if (!CONFIG_PATH.exists()) CONFIG_PATH.mkdir();
        try (InputStream background = getBackgroundImage()) {
            if (background != null && !BackgroundTexture.toFile().exists()) {
                Files.copy(background, BackgroundTexture, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception ignored) {}
        net.exmo.sre.record.client.MatchRecordClientNetwork.registerClientReceivers();
    }
}
