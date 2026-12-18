package io.wifi.starrailexpress.contract.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.function.BooleanSupplier;

/**
 * Nocturnal Sleeper Express 跨层唯一权威视觉色板、45° 八边形斜切几何与子步进二阶物理弹簧底座（置于 L1 sourceSets.api）。
 *
 * <p>根治痛点 4 &amp; 痛点 6：
 * <ul>
 *   <li>彻底消除 L1 {@code NocturnalUiMotion} 与 L2 {@code NocturnalMotion} 的完全重复代码及 {@code InGameInventoryBackdrop} 反射桥接。</li>
 *   <li>100% 无头 JUnit 5 {@code <clinit>} 安全：本类不引用 {@code SRE}、{@code BuiltInRegistries}、{@code SoundEvent} 或 {@code RenderSystem}，
 *       可在未执行 {@code Bootstrap.bootStrap()} 的纯单元测试中直接测试物理积分与切角几何。</li>
 * </ul>
 */
public final class NocturnalDesignTokens {

    /** 精确 45° 正八边形斜切内缩比例常数：2 - sqrt(2) ≈ 0.58578644f */
    public static final float CHAMFER_INSET_K = 2.0f - (float) Math.sqrt(2.0);

    // Level -1: Recessed Guilloché Velvet
    public static final int COLOR_VELVET_TOP    = 0xFF070C16;
    public static final int COLOR_VELVET_BOTTOM = 0xFF050911;

    // Level 0: Midnight Morocco Leather & Dual Antique Brushed Brass
    public static final int COLOR_LEATHER_TOP     = 0xFF121C32;
    public static final int COLOR_LEATHER_BOTTOM  = 0xFF090F1D;
    public static final int COLOR_BRASS_SPECULAR  = 0xFFF4D894;
    public static final int COLOR_BRASS_PRIMARY   = 0xFFD0A658;
    public static final int COLOR_BRASS_AGED      = 0xFF8A6A35;
    public static final int COLOR_BRASS_SHADOW    = 0xFF4A3B22;
    public static final int COLOR_COLD_BRONZE_HUD = 0xFF5C4928;

    // Level +1: Aged Cotton-Rag Perforated Tickets
    public static final int COLOR_TICKET_PAPER_TOP    = 0xFFF3E9D2;
    public static final int COLOR_TICKET_PAPER_BOTTOM = 0xFFE7D8B6;
    public static final float WET_INK_STAMP_ANGLE_DEG = -11.0f;

    /** CJK + Minecraft 字体渲染器安全 Alpha 阈值（防止 < 8 Alpha 被原版 Font 当作完全不透明渲染造成文本闪烁） */
    public static final int MIN_SAFE_FONT_ALPHA = 8;

    /** <= 2ms 固定最大物理积分步长，防止低帧率卡顿导致的二阶弹簧数值爆炸 */
    public static final float MAX_SPRING_SUBSTEP_SECONDS = 0.002f;

    private static volatile BooleanSupplier lowMotionProvider = () -> false;

    private NocturnalDesignTokens() {}

    /** 由客户端初始化时绑定至 F6 全局低动效偏好，零反射跨 L1/L2/L3/L4 共享 */
    public static void bindLowMotionProvider(BooleanSupplier provider) {
        if (provider != null) {
            lowMotionProvider = provider;
        }
    }

    public static boolean isLowMotionEnabled() {
        return lowMotionProvider.getAsBoolean();
    }

    /** 计算 45° 斜切八边形的角落内缩像素长度 */
    public static float computeChamferInset(float cornerRadius) {
        return Math.max(0.0f, cornerRadius * CHAMFER_INSET_K);
    }

    /** 防闪烁安全文本绘制守卫：当 ARGB Alpha < 8 时直接跳过绘制 */
    public static void drawSafeString(
            GuiGraphics graphics,
            Font font,
            String text,
            int x,
            int y,
            int argbColor,
            boolean dropShadow
    ) {
        if (((argbColor >>> 24) & 0xFF) < MIN_SAFE_FONT_ALPHA) {
            return;
        }
        graphics.drawString(font, text, x, y, argbColor, dropShadow);
    }

    /**
     * 确定性 <= 2ms 子步进二阶阻尼弹簧（支持 F6 低动效一键瞬时收敛）。
     */
    public static class Spring1D {
        public static final float MAX_SUBSTEP_SEC = MAX_SPRING_SUBSTEP_SECONDS;
        public static final float MAX_FRAME_DT_SEC = 0.100f;
        private static final float REST_POS_EPS = 1.0e-4f;
        private static final float REST_VEL_EPS = 1.0e-3f;

        private float target;
        private final float angularFrequency;
        private final float dampingRatio;
        private float pos;
        private float vel;

        public Spring1D() {
            this(0.0f);
        }

        public float value() {
            return this.pos;
        }

        public Spring1D(float initialPos) {
            this(initialPos, 24.0f, 0.88f);
        }

        public Spring1D(float initialPos, float angularFrequency, float dampingRatio) {
            this.angularFrequency = Math.max(0.1f, angularFrequency);
            this.dampingRatio = Math.max(0.05f, dampingRatio);
            this.pos = Float.isFinite(initialPos) ? initialPos : 0.0f;
            this.target = this.pos;
            this.vel = 0.0f;
        }

        public void setTarget(float value) {
            if (Float.isFinite(value)) target = value;
            if (isLowMotionEnabled()) snapToTarget();
        }

        public void snapToTarget() { snap(target); }

        public float target() { return target; }

        public float update(float deltaSeconds) {
            return step(target, deltaSeconds, angularFrequency, dampingRatio, isLowMotionEnabled());
        }

        public boolean isAtRest(float target, float posEps, float velEps) {
            return Math.abs(target - pos) <= posEps && Math.abs(vel) <= velEps;
        }

        public float pos() {
            return pos;
        }

        public float vel() {
            return vel;
        }

        public void snap(float value) {
            if (Float.isFinite(value)) {
                this.target = value;
                this.pos = value;
            }
            this.vel = 0.0f;
        }

        public void impulse(float dv) {
            if (Float.isFinite(dv)) {
                this.vel += dv;
            }
        }

        public boolean isAtRest(float target) {
            return Math.abs(target - pos) <= REST_POS_EPS && Math.abs(vel) <= REST_VEL_EPS;
        }

        public float step(float target, float dtSec, float omega, float zeta, boolean lowMotion) {
            if (!Float.isFinite(target)) {
                return pos;
            }
            this.target = target;
            if (lowMotion || omega <= 0.0f) {
                snap(target);
                return pos;
            }
            if (!Float.isFinite(dtSec) || dtSec <= 0.0f) {
                return pos;
            }
            float clampedDt = Math.min(dtSec, MAX_FRAME_DT_SEC);
            float w = Math.max(0.001f, omega);
            float z = Math.max(0.0f, zeta);
            float w2 = w * w;
            float twoZW = 2.0f * z * w;

            int substeps = Math.max(1, (int) Math.ceil(clampedDt / MAX_SUBSTEP_SEC));
            float h = clampedDt / substeps;

            float x = this.pos;
            float v = this.vel;
            for (int i = 0; i < substeps; i++) {
                // 4-stage RK4 over each <= 2ms substep for machine-precision framerate invariance
                float k1x = v;
                float k1v = w2 * (target - x) - twoZW * v;

                float x2 = x + 0.5f * h * k1x;
                float v2 = v + 0.5f * h * k1v;
                float k2x = v2;
                float k2v = w2 * (target - x2) - twoZW * v2;

                float x3 = x + 0.5f * h * k2x;
                float v3 = v + 0.5f * h * k2v;
                float k3x = v3;
                float k3v = w2 * (target - x3) - twoZW * v3;

                float x4 = x + h * k3x;
                float v4 = v + h * k3v;
                float k4x = v4;
                float k4v = w2 * (target - x4) - twoZW * v4;

                x += (h / 6.0f) * (k1x + 2.0f * k2x + 2.0f * k3x + k4x);
                v += (h / 6.0f) * (k1v + 2.0f * k2v + 2.0f * k3v + k4v);
            }

            if (Math.abs(target - x) <= REST_POS_EPS && Math.abs(v) <= REST_VEL_EPS) {
                this.pos = target;
                this.vel = 0.0f;
            } else {
                this.pos = x;
                this.vel = v;
            }
            return this.pos;
        }
    }
}
