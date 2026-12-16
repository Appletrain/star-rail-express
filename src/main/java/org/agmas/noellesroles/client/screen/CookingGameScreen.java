// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.util.TickTimer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec2;
import org.agmas.noellesroles.client.animation.AbstractAnimation;
import org.agmas.noellesroles.client.animation.AnimationTimeLineManager;
import org.agmas.noellesroles.client.animation.BezierAnimation;
import org.agmas.noellesroles.client.animation.ConstantSpeedAnimation;
import org.agmas.noellesroles.client.widget.TextureWidget;
import org.agmas.noellesroles.client.widget.TimerWidget;
import org.agmas.noellesroles.packet.ChefCookC2SPacket;
import org.agmas.noellesroles.utils.Pair;
import org.lwjgl.glfw.GLFW;
import java.awt.*;
import java.util.*;
import java.util.List;
import static java.lang.Math.abs;
public class CookingGameScreen extends AbstractPixelScreen {
    public static class GameItem {
        public static boolean isOverlap(GameItem item1, GameItem item2) {
            return item1.imgWidget.getY() < item2.imgWidget.getBottom() && item1.imgWidget.getBottom() > item2.imgWidget.getY() &&
                    item1.imgWidget.getX() < item2.imgWidget.getRight() && item1.imgWidget.getRight() > item2.imgWidget.getX();
        }
        public GameItem(int i, int j, int k, int l, int textureWidth, int textureHeight, ResourceLocation texture) {
            imgWidget = new TextureWidget(i, j, k, l, textureWidth, textureHeight, texture);
        }
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
            imgWidget.render(guiGraphics, mouseX, mouseY, delta);
        }
        public void tick() {
        }
        protected TextureWidget imgWidget;
        protected boolean isRemovable = false;
    }
    public static class FoodCard extends GameItem {
        public FoodCard(int i, int j, int k, int l, int buffID, float buffSecond) {
            super(i, j, k, l, BASE_FOOD_SIZE, BASE_FOOD_SIZE, ResourceLocation.fromNamespaceAndPath(
                            "noellesroles", "textures/gui/cooking/buff" + buffID + ".png"));
            this.buffSecond = buffSecond;
            this.buffID = buffID;
        }
        @Override public void tick() {
            velocity += gravity;
            imgWidget.setY((int) (imgWidget.getY() + velocity));
        }
        private static float gravity = 0f;
        private float buffSecond = 0;
        private float velocity = 0;
        private int buffID = 0;
    }
    public static class Pan extends GameItem {
        public Pan(int boundMinX, int boundMaxX, int y, int imgW, int imgH, int velocity) {
            super(boundMinX, y, imgW, imgH, PAN_WIDTH, PAN_HEIGHT, ResourceLocation.fromNamespaceAndPath(
                            "noellesroles", "textures/gui/cooking/pan.png"));
            this.minX = boundMinX;
            this.maxX = boundMaxX;
            this.velocity = velocity;
        }
        @Override public void tick() {
            float deltaX = 0;
            if (isLeft)
                deltaX -= velocity * (isShiftKeyDown ? velocityScale : 1);
            if (isRight)
                deltaX += velocity * (isShiftKeyDown ? velocityScale : 1);
            if ((deltaX < 0 && imgWidget.getX() > minX) || (deltaX > 0 && imgWidget.getX() + PAN_WIDTH < maxX)) {
                imgWidget.setX((int) (imgWidget.getX() + deltaX));
            }
            if (imgWidget.getX() < minX) { imgWidget.setX(minX); }
            if (imgWidget.getRight() > maxX) { imgWidget.setX(maxX - imgWidget.getWidth()); }
        }
        private static final int PAN_WIDTH = 23;
        private static final int PAN_HEIGHT = 7;
        private static final float velocityScale = 2.f;
        private final int minX, maxX;
        private boolean isLeft = false;
        private boolean isRight = false;
        private boolean isShiftKeyDown = false;
        private int velocity = 0;
    }
    public static class InfoCard extends AbstractWidget {
        public InfoCard(int i, int j, int k, int l, int buffID) {
            this(i, j, k, l, buffID, BASE_FOOD_SIZE, BASE_FOOD_SIZE, ResourceLocation.fromNamespaceAndPath(
                            "noellesroles", "textures/gui/cooking/buff" + buffID + ".png"));
        }
        public InfoCard(int i, int j, int k, int l, int buffID, int textureWidth, int textureHeight, ResourceLocation texture) {
            super(i, j, k, l, Component.empty());
            infoImg = new TextureWidget(i, j, l, l, textureWidth, textureHeight, texture);
            this.buffID = buffID;
        }
        public float getBuffSecond() { return buffSecond; }
        public void addBuffSecond(float buffSecond) {
            this.buffSecond += buffSecond;
            if (this.buffSecond < 0)
                this.buffSecond = 0;
            if (this.buffSecond > MAX_BUFF_TIME)
                this.buffSecond = MAX_BUFF_TIME;
            percentage = this.buffSecond / MAX_BUFF_TIME;
        }
        public void setBuffSecond(float buffSecond) {
            this.buffSecond = buffSecond;
            if (this.buffSecond < 0)
                this.buffSecond = 0;
            if (this.buffSecond > MAX_BUFF_TIME)
                this.buffSecond = MAX_BUFF_TIME;
            percentage = this.buffSecond / MAX_BUFF_TIME;
        }
        @Override public void setX(int x) {
            super.setX(x);
            infoImg.setX(x);
        }
        @Override public void setY(int y) {
            super.setY(y);
            infoImg.setY(y);
        }
        @Override protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            infoImg.render(guiGraphics, mouseX, mouseY, delta);
            int barX = getX() + infoImg.getWidth();
            int barY = getY() + infoImg.getHeight() / 2 - infoImg.getHeight() / 4;
            int barWidth = width - INFO_BOUND * 2 - infoImg.getWidth();
            int barHeight = infoImg.getHeight() / 4;
            MinigameUI.progressBar(guiGraphics, barX + 2, barY, Math.max(8, barWidth - 4), Math.max(4, barHeight), percentage, MinigameUI.BRASS);
            guiGraphics.setColor(1, 1, 1, 1f);
        }
        public float getAlpha() { return alpha; }
        @Override protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
        }
        public static final Pair<Color, Color> PROCESS_BAR_COLOR = new Pair<>(new Color(0xFF000000, true),
                new Color(0xFF77CCFF, true));
        private TextureWidget infoImg;
        private float buffSecond = 0;
        private float percentage = 0;
        private int buffID = 0;
    }
    public static class ScoreCard extends GameItem {
        public ScoreCard(int i, int j, int k, int l, int buffID, float time, Font font) {
            super(i, j, k, k, BASE_FOOD_SIZE, BASE_FOOD_SIZE, ResourceLocation.fromNamespaceAndPath(
                            "noellesroles", "textures/gui/cooking/buff" + buffID + ".png"));
            scoreText = new AlphaStringWidget(i, j + k, k, l - k,
                    Component.translatable("screen.noellesroles.chef.result.seconds", String.format("%.1f", time)), font);
        }
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
            super.render(guiGraphics, mouseX, mouseY, delta);
            scoreText.render(guiGraphics, mouseX, mouseY, delta);
        }
        AlphaStringWidget scoreText;
    }
    public static class AlphaStringWidget extends StringWidget {
        public AlphaStringWidget(int i, int j, int k, int l, Component component, Font font) {
            super(i, j, k, l, component, font);
        }
        public float getAlpha() { return alpha; }
    }
    public CookingGameScreen() {
        super(Component.empty());
        randomSource = RandomSource.create();
        infoCards = new HashMap<>();
    }
    @Override protected void init() {
        super.init();
        foods.clear();
        catchFeedBackStrings.clear();
        animations.clear();
        infoCards.clear();
        tickTimers.clear();
        timerWidgets.clear();
        buffTimers.clear();
        scoreCards.clear();
        lastInfoCards.clear();
        isInitialized = false;
        isTimeout = false;
        isInitScore = false;
        resultSent = false;
        gravity = (float) (2 * height) / (FALL_TICKS * FALL_TICKS);
        FoodCard.gravity = this.gravity;
        nextTick = 0;
        curTime = DURATION / 20;
        gameStartX = (int) (width * (1f - GAME_BOUND));
        curScoreBarHeight = 0;
        maxScoreBarHeight = 0;
        while (BASE_FOOD_SIZE * ROW_FOOD_NUM * (pixelSize + 1) < (width - gameStartX))
            ++pixelSize;
        foodScaleBounds.first = FOOD_SCALE_BOUNDS.first;
        foodScaleBounds.second = FOOD_SCALE_BOUNDS.second;
        foodScaleBounds.first *= pixelSize;
        foodScaleBounds.second *= pixelSize;
        pan = new Pan(gameStartX, width, height - (BASE_FOOD_SIZE * pixelSize) / 2, Pan.PAN_WIDTH * pixelSize,
                Pan.PAN_HEIGHT * pixelSize, (int) (width * (1f - GAME_BOUND) / 10));
        int strWidgetSize = BASE_FOOD_SIZE * pixelSize * 2;
        float scaleX = centerX - strWidgetSize * START_STRING_SCALE / 2;
        float scaleY = centerY + strWidgetSize * START_STRING_SCALE / 2;
        int originalX = (int) (scaleX / START_STRING_SCALE);
        int originalY = (int) (scaleY / START_STRING_SCALE);
        timeLineStringWidget = new AlphaStringWidget(originalX, originalY, strWidgetSize, strWidgetSize, Component.literal("3"),
                font);
        timeLineStringWidget.active = true;
        pausedStringWidget = new AlphaStringWidget(originalX, (int) (centerY / START_STRING_SCALE - (float) strWidgetSize / 2),
                strWidgetSize, strWidgetSize, Component.literal("Paused"), font);
        TickTimer gameTimer = new TickTimer(20, false, tickTimer -> {
                    --curTime;
                    if (curTime >= 0)
                        timeLineStringWidget.setMessage(Component.literal(curTime + ""));
                });
        tickTimers.add(gameTimer);
        tickTimers.add(new TickTimer(DURATION, true, tickTimer -> {
                    isTimeout = true;
                    timeLineStringWidget.setMessage(Component.literal("Time Out"));
                    timeLineStringWidget.setPosition(originalX, (int) (centerY / START_STRING_SCALE - (float) strWidgetSize / 2));
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                                    SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F
                            )
                    );
                    gameTimer.setOneShot(false);
                    buffTimers.add(new TickTimer(10, true, tickTimer2 -> {
                                int textHeight = 20;
                                int scoreCardSize = BASE_FOOD_SIZE * pixelSize * 2;
                                int rowNum = (infoCards.size() + ROW_BUFF_NUM - 1) / ROW_BUFF_NUM;
                                scoreBarWidth = INFO_BOUND * 2 + (scoreCardSize + INFO_INTERVAL) * ROW_BUFF_NUM
                                        - INFO_INTERVAL;
                                maxScoreBarHeight = INFO_BOUND * 2
                                        + (scoreCardSize + textHeight + INFO_INTERVAL) * rowNum - INFO_INTERVAL;
                                int aniTick = 10;
                                animations.add(BezierAnimation.builder(timeLineStringWidget, new Vec2(0, maxScoreBarHeight),
                                        aniTick).setCallback(vec -> {
                                            curScoreBarHeight += (int) vec.y;
                                        }).build());
                                isInitScore = true;
                                timeLineStringWidget.active = false;
                                buffTimers.add(new TickTimer(aniTick, true, tickTimer3 -> {
                                            int curX = INFO_BOUND + centerX - scoreBarWidth / 2;
                                            int curY = INFO_BOUND + centerY - maxScoreBarHeight / 2;
                                            int curNum = 1;
                                            for (Map.Entry<Integer, InfoCard> entry : infoCards.entrySet()) {
                                                if (curNum > ROW_BUFF_NUM) {
                                                    curX = INFO_BOUND + centerX - scoreBarWidth / 2;
                                                    curY += scoreCardSize + INFO_INTERVAL + textHeight;
                                                    curNum = 1;
                                                }
                                                scoreCards.add(new ScoreCard(curX, curY, scoreCardSize,
                                                        scoreCardSize + textHeight, entry.getValue().buffID,
                                                        entry.getValue().buffSecond, font));
                                                ++curNum;
                                                curX += scoreCardSize + INFO_INTERVAL;
                                            }
                                            sendResult();
                                            Button closeBtn = new MinigameUI.BrassButton(
                                                    this.centerX - 54, Math.min(this.height - 28, this.centerY + 60), 108, 20,
                                                    Component.translatable("screen.noellesroles.chef.result.close"),
                                                    true, null, btn -> this.onClose());
                                            addRenderableWidget(closeBtn);
                                        })
                                );
                            }));
                }));
        animationTimeLineManager = AnimationTimeLineManager.builder().addAnimation(0f, new BezierAnimation(timeLineStringWidget,
                        new Vec2(0, (float) -strWidgetSize * 1.5f), 20)).addAnimation(1f, new BezierAnimation(
                        timeLineStringWidget, new Vec2(0, (float) -strWidgetSize * 1.5f), 20))
                .addAnimation(2f, new BezierAnimation(timeLineStringWidget, new Vec2(0, (float) -strWidgetSize * 1.5f), 20))
                .addAnimation(3f, new BezierAnimation(timeLineStringWidget, new Vec2(0, (float) -strWidgetSize * 1.5f), 20))
                .build();
        timerWidgets.add(new TimerWidget(0, true, (timerWidget) -> {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F
                            )
                    );
                }));
        timerWidgets.add(new TimerWidget(1, true, (timerWidget) -> {
                    timeLineStringWidget.setMessage(Component.literal("2"));
                    timeLineStringWidget.setY(originalY);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F
                            )
                    );
                }));
        timerWidgets.add(new TimerWidget(2, true, (timerWidget) -> {
                    timeLineStringWidget.setMessage(Component.literal("1"));
                    timeLineStringWidget.setY(originalY);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F
                            )
                    );
                }));
        timerWidgets.add(new TimerWidget(3, true, (timerWidget) -> {
                    timeLineStringWidget.setMessage(Component.literal("GO"));
                    timeLineStringWidget.setY(originalY);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.END_PORTAL_SPAWN, 1.0F
                            )
                    );
                }));
        timerWidgets.add(new TimerWidget(4, true, (timerWidget) -> {
                    isInitialized = true;
                    timeLineStringWidget.setMessage(Component.literal(curTime + ""));
                    timeLineStringWidget.setPosition(centerX - strWidgetSize / 2, 0);
                }));
    }
    @SuppressWarnings("unused")
    @Override public void tick() {
        super.tick();
        if (!isInitialized || isPaused)
            return;
        tickTimers.forEach(TickTimer::tick);
        tickTimers.removeIf(TickTimer::isFinished);
        if (!tickTimers.isEmpty()) {
            tickTimers.addAll(buffTimers);
            buffTimers.clear();
        }
        if (isTimeout)
            return;
        if (foods.size() < MAX_FOOD_COUNT && nextTick <= 0) {
            int buffID = 0;
            while (buffID == 0)
                buffID = randomSource.nextInt(BUFF_BOUNDS.first, BUFF_BOUNDS.second);
            float v_min = 50f * height / FALL_TICKS;
            float v_max = 100f * height / FALL_TICKS;
            float v = v_min + Math.min((float) abs(randomSource.nextGaussian()), 3);
            nextTick = randomSource.nextInt(FOOD_GENERATE_TICKS);
            float buffTimePercentage = randomSource.nextFloat();
            float buffTime = (BUFF_SECONDS.second - BUFF_SECONDS.first) * buffTimePercentage + BUFF_SECONDS.first;
            int scale = (int) ((foodScaleBounds.second - foodScaleBounds.first) * buffTimePercentage
                    + foodScaleBounds.first);
            foods.add(new FoodCard(randomSource.nextInt(gameStartX, width - BASE_FOOD_SIZE * pixelSize), 0,
                    BASE_FOOD_SIZE * pixelSize + scale, BASE_FOOD_SIZE * pixelSize + scale, buffID, buffTime));
        }
        pan.tick();
        foods.forEach(food -> {
            if (!food.isRemovable) {
                food.tick();
                if (GameItem.isOverlap(food, pan) && food.imgWidget.getBottom() >= pan.imgWidget.getBottom()) {
                    food.isRemovable = true;
                    if (!infoCards.containsKey(food.buffID)) {
                        infoCards.put(food.buffID, new InfoCard(INFO_BOUND, height, gameStartX - INFO_BOUND * 2,
                                BASE_FOOD_SIZE * pixelSize, food.buffID));
                        animations.add(BezierAnimation.builder(infoCards.get(food.buffID), new Vec2(0, INFO_BOUND
                                                + (BASE_FOOD_SIZE * pixelSize + INFO_INTERVAL) * (infoCards.size() - 1)
                                                - height), STRING_DURATION_TICKS).build());
                        lastInfoCards.add(infoCards.get(food.buffID));
                    }
                    infoCards.get(food.buffID).addBuffSecond(food.buffSecond);
                    List<Pair<Integer, InfoCard>> curInfoCardsList = new ArrayList<>();
                    for (int i = 0; i < lastInfoCards.size(); ++i)
                        curInfoCardsList.add(new Pair<>(i, lastInfoCards.get(i)));
                    curInfoCardsList.sort((o1, o2) ->
                        Float.compare(o2.second.buffSecond, o1.second.buffSecond));
                    for (int i = 0; i < lastInfoCards.size(); ++i) {
                        if (i == curInfoCardsList.get(i).first)
                            continue;
                        animations.add(BezierAnimation.builder(lastInfoCards.get(curInfoCardsList.get(i).first), new Vec2(0,
                                        (BASE_FOOD_SIZE * pixelSize + INFO_INTERVAL) * (i - curInfoCardsList.get(i).first)),
                                STRING_DURATION_TICKS).build());
                    }
                    for (int i = 0; i < lastInfoCards.size(); ++i)
                        if (i != curInfoCardsList.get(i).first)
                            lastInfoCards.set(i, curInfoCardsList.get(i).second);
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GENERIC_SPLASH, 1.0F,
                                    1.0F
                    ));
                    String symbol = food.buffSecond > 0 ? "+" : "";
                    AlphaStringWidget addSecStr = new AlphaStringWidget(food.imgWidget.getX() - food.imgWidget.getWidth() / 2,
                            food.imgWidget.getY() - food.imgWidget.getHeight() / 2, food.imgWidget.getWidth() * 2,
                            food.imgWidget.getHeight(),
                            Component.literal(symbol + String.format("%.1f", food.buffSecond) + " Second"), font);
                    catchFeedBackStrings.add(addSecStr);
                    animations.add(new ConstantSpeedAnimation(addSecStr, new Vec2(0, (float) -food.imgWidget.getHeight() / 2),
                            STRING_DURATION_TICKS));
                    animations.add(BezierAnimation.builder(addSecStr, new Vec2(-1f, 0), STRING_DURATION_TICKS)
                            .setControl(new Vec2(-0.1f, 0), new Vec2(-0.5f, 0)).setCallback(vec -> {
                                        addSecStr.setAlpha(addSecStr.getAlpha() + vec.x);
                                    }).build());
                } else if (food.imgWidget.getY() > height)
                    food.isRemovable = true;
            }
        });
        while (!foods.isEmpty() && foods.peek().isRemovable)
            foods.removeFirst();
        --nextTick;
    }
    @Override public void render(GuiGraphics guiGraphics, int i, int j, float f) {
        MinigameUI.dim(guiGraphics, width, height);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        if (!isPaused) {
            animations.forEach(animation -> animation.renderUpdate(f));
            animationTimeLineManager.renderUpdate(f);
            timerWidgets.forEach(timerWidget -> timerWidget.onRenderUpdate(f));
            timerWidgets.removeIf(TimerWidget::isFinished);
        }
        MinigameUI.panel(guiGraphics, 4, 4, Math.max(24, gameStartX - 2), height - 4, 0, true);
        infoCards.forEach((integer, infoCard) -> infoCard.render(guiGraphics, i, j, f));
        foods.forEach(food -> food.render(guiGraphics, i, j, f));
        pan.render(guiGraphics, i, j, f);
        catchFeedBackStrings.forEach(stringWidget -> {
            guiGraphics.setColor(1f, 1f, 1f, stringWidget.getAlpha());
            stringWidget.render(guiGraphics, i, j, f);
        });
        guiGraphics.setColor(1f, 1f, 1f, 1f);
        if (timeLineStringWidget.active) {
            if (!isInitialized || isTimeout) {
                PoseStack startStringPoseStack = guiGraphics.pose();
                startStringPoseStack.pushPose();
                startStringPoseStack.scale(START_STRING_SCALE, START_STRING_SCALE, 1.0f);
                timeLineStringWidget.render(guiGraphics, i, j, f);
                startStringPoseStack.popPose();
            } else
                timeLineStringWidget.render(guiGraphics, i, j, f);
        }
        if (isPaused && pausedStringWidget.active) {
            PoseStack startStringPoseStack = guiGraphics.pose();
            startStringPoseStack.pushPose();
            startStringPoseStack.scale(START_STRING_SCALE, START_STRING_SCALE, 1.0f);
            pausedStringWidget.render(guiGraphics, i, j, f);
            startStringPoseStack.popPose();
        }
        String tipText = TrainHudChrome.cleanPlainText(Component.translatable("screen.noellesroles.cook.cookgameTip"));
        int tipW = font.width(tipText) + 14;
        MinigameUI.panel(guiGraphics, width - tipW - 6, 6, width - 6, 22, 0, false);
        NocturnalUiMotion.drawSafeString(guiGraphics, this.font, tipText, width - tipW + 1, 10, MinigameUI.WHITE, true);
        if (isTimeout && isInitScore && curScoreBarHeight > 8) {
            int sx1 = centerX - scoreBarWidth / 2 - 8;
            int sy1 = centerY - maxScoreBarHeight / 2 - 8;
            int sx2 = centerX + scoreBarWidth / 2 + 8;
            int sy2 = centerY - maxScoreBarHeight / 2 + curScoreBarHeight + 8;
            MinigameUI.panel(guiGraphics, sx1, sy1, sx2, sy2, 0, true);
            scoreCards.forEach(scoreCard -> scoreCard.render(guiGraphics, i, j, f));
        }
        super.render(guiGraphics, i, j, f);
        while (!animations.isEmpty() && animations.peek().isFinished())
            animations.removeFirst();
        while (!catchFeedBackStrings.isEmpty() && catchFeedBackStrings.peek().getAlpha() <= 0.01f)
            catchFeedBackStrings.removeFirst();
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return switch (keyCode) {
            case GLFW.GLFW_KEY_A -> {
                pan.isLeft = true;
                yield true;
            }
            case GLFW.GLFW_KEY_D -> {
                pan.isRight = true;
                yield true;
            }
            case GLFW.GLFW_KEY_LEFT_SHIFT -> {
                pan.isShiftKeyDown = true;
                yield true;
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (isTimeout || pan.isShiftKeyDown) {
                    sendResult();
                    yield super.keyPressed(keyCode, scanCode, modifiers);
                }
                isPaused = !isPaused;
                pausedStringWidget.active = isPaused;
                yield true;
            }
            default -> super.keyPressed(keyCode, scanCode, modifiers);
        };
    }
    @Override public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return switch (keyCode) {
            case GLFW.GLFW_KEY_A -> {
                pan.isLeft = false;
                yield true;
            }
            case GLFW.GLFW_KEY_D -> {
                pan.isRight = false;
                yield true;
            }
            case GLFW.GLFW_KEY_LEFT_SHIFT -> {
                pan.isShiftKeyDown = false;
                yield true;
            }
            default -> super.keyReleased(keyCode, scanCode, modifiers);
        };
    }
    private void sendResult() {
        if (resultSent) {
            return;
        }
        resultSent = true;
        Map<Integer, Float> resultBuffTime = new HashMap<>();
        for (Map.Entry<Integer, InfoCard> entry : infoCards.entrySet())
            resultBuffTime.put(entry.getKey(), entry.getValue().buffSecond);
        ClientPlayNetworking.send(new ChefCookC2SPacket(resultBuffTime));
    }
    private static final Pair<Integer, Integer> BUFF_BOUNDS = new Pair<>(-3, 8);
    private static final Pair<Integer, Integer> FOOD_SCALE_BOUNDS = new Pair<>(-5, 5);
    private static final Pair<Float, Float> BUFF_SECONDS = new Pair<>(0.5f, 15f);
    @SuppressWarnings("unused")
    private static final Pair<Float, Float> INTRODUCTION_SIZE = new Pair<>(0.5f, 0.7f);
    private static final Pair<Color, Color> INFO_BG_COLOR = new Pair<>(new Color(0x4F555555, true), new Color(0xFF77CCFF, true));
    private static final float GAME_BOUND = 0.8f;
    private static final float MAX_BUFF_TIME = 60f;
    private static final float START_STRING_SCALE = 2f;
    private static final int BASE_FOOD_SIZE = 16;
    private static final int ROW_FOOD_NUM = 15;
    private static final int MAX_FOOD_COUNT = 15;
    private static final int FALL_TICKS = 40;
    private static final int FOOD_GENERATE_TICKS = 15;
    private static final int STRING_DURATION_TICKS = 30;
    private static final int INFO_BOUND = 5;
    private static final int INFO_INTERVAL = 5;
    private static final int DURATION = 200;
    private static final int ROW_BUFF_NUM = 4;
    private final Deque<AbstractAnimation> animations = new ArrayDeque<>();
    private final Deque<AlphaStringWidget> catchFeedBackStrings = new ArrayDeque<>();
    private final Deque<FoodCard> foods = new ArrayDeque<>();
    private final List<TickTimer> tickTimers = new ArrayList<>();
    private final List<TickTimer> buffTimers = new ArrayList<>();
    private final List<TimerWidget> timerWidgets = new ArrayList<>();
    private final List<ScoreCard> scoreCards = new ArrayList<>();
    private final List<InfoCard> lastInfoCards = new ArrayList<>();
    private final Map<Integer, InfoCard> infoCards;
    private final Pair<Integer, Integer> foodScaleBounds = new Pair<>(FOOD_SCALE_BOUNDS.first, FOOD_SCALE_BOUNDS.second);
    private final RandomSource randomSource;
    private AnimationTimeLineManager animationTimeLineManager = null;
    private AlphaStringWidget timeLineStringWidget = null;
    private AlphaStringWidget pausedStringWidget = null;
    private Pan pan;
    private boolean isInitialized = false;
    private boolean isTimeout = false;
    private boolean isInitScore = false;
    private boolean isPaused = false;
    private boolean resultSent = false;
    private float gravity;
    private int scoreBarWidth;
    private int maxScoreBarHeight;
    private int curScoreBarHeight;
    private int gameStartX;
    private int nextTick;
    private int curTime;
}
