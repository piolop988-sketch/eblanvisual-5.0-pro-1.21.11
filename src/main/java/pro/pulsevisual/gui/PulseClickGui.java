package pro.pulsevisual.gui;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import pro.pulsevisual.combat.CombatEffects;
import pro.pulsevisual.config.ConfigManager;
import pro.pulsevisual.config.Lang;
import pro.pulsevisual.config.PulseConfig;
import pro.pulsevisual.config.Theme;
import pro.pulsevisual.render.RenderUtil;
import pro.pulsevisual.util.PulseSounds;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Pulse Visual 5.0 Pro ClickGUI:
 * - Sleek dark translucent Pulse-style window with left sidebar & accent glows
 * - LMB toggles any module ON/OFF
 * - RMB (or clicking the "..." badge) opens the module's Settings Drawer
 */
public class PulseClickGui extends Screen {
    private static final String[] CATEGORIES = {"HUD", "COMBAT", "WORLD", "PLAYER", "WINTER"};
    private static final String[] CAT_ICONS = {"#", "*", "O", ">", "+"};
    private static int activeCat = 0;

    private record SettingDef(String label, String kind,
                              BooleanSupplier boolGet, Consumer<Boolean> boolSet,
                              Supplier<String> valGet, IntConsumer stepper) {
        static SettingDef toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
            return new SettingDef(label, "BOOL", get, set, null, null);
        }
        static SettingDef cycle(String label, Supplier<String> valGet, IntConsumer stepper) {
            return new SettingDef(label, "MODE", null, null, valGet, stepper);
        }
        static SettingDef number(String label, Supplier<String> valGet, IntConsumer stepper) {
            return new SettingDef(label, "NUM", null, null, valGet, stepper);
        }
    }

    private record ModuleDef(String name, String subtitle, BooleanSupplier getter, Consumer<Boolean> setter, List<SettingDef> settings) {}

    private static final class Snowflake {
        float x, y, speed, size, sway;
        Snowflake(float x, float y, float speed, float size, float sway) {
            this.x = x; this.y = y; this.speed = speed; this.size = size; this.sway = sway;
        }
    }

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private final List<Snowflake> snowflakes = new ArrayList<>();
    private final List<ModuleDef> modules = new ArrayList<>();
    private final Random random = new Random();

    private ModuleDef selectedModule = null;
    private int panelX, panelY;
    private final int panelW = 524, panelH = 324;
    private final int sidebarW = 112;
    private final int drawerW = 166;

    public PulseClickGui() {
        super(Text.literal("Pulse Visual 5.0 Pro"));
    }

    @Override
    protected void init() {
        snowflakes.clear();
        for (int i = 0; i < 46; i++) {
            snowflakes.add(new Snowflake(
                    random.nextFloat() * Math.max(1, this.width),
                    random.nextFloat() * Math.max(1, this.height),
                    0.42f + random.nextFloat() * 0.85f,
                    1f + random.nextFloat() * 2f,
                    random.nextFloat() * 6.28f));
        }
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        rebuildModules();
    }

    private void rebuildModules() {
        modules.clear();
        PulseConfig cfg = PulseConfig.INSTANCE;
        switch (activeCat) {
            case 0 -> { // HUD
                modules.add(new ModuleDef("Watermark", "Top pill + FPS", () -> cfg.watermark, v -> cfg.watermark = v,
                        List.of(
                                SettingDef.toggle("Show Coords", () -> cfg.showCoords, v -> cfg.showCoords = v),
                                SettingDef.toggle("Show Ping", () -> cfg.showPing, v -> cfg.showPing = v),
                                SettingDef.toggle("Rainbow", () -> cfg.rainbowHud, v -> cfg.rainbowHud = v)
                        )));
                modules.add(new ModuleDef("TargetHUD", "Target card", () -> cfg.targetHud, v -> cfg.targetHud = v,
                        List.of(SettingDef.toggle("Rainbow", () -> cfg.rainbowHud, v -> cfg.rainbowHud = v))));
                modules.add(new ModuleDef("ArmorHUD", "Equipment bar", () -> cfg.armorHud, v -> cfg.armorHud = v, List.of()));
                modules.add(new ModuleDef("PotionHUD", "Active effects", () -> cfg.effectsHud, v -> cfg.effectsHud = v, List.of()));
                modules.add(new ModuleDef("Keystrokes", "WASD + CPS", () -> cfg.keystrokes, v -> cfg.keystrokes = v, List.of()));
                modules.add(new ModuleDef("ArrayList", "Active list", () -> cfg.arrayList, v -> cfg.arrayList = v,
                        List.of(SettingDef.toggle("Rainbow", () -> cfg.rainbowHud, v -> cfg.rainbowHud = v))));
                modules.add(new ModuleDef("Cooldowns", "Pearl / totem", () -> cfg.cooldownsHud, v -> cfg.cooldownsHud = v, List.of()));
                modules.add(new ModuleDef("Crosshair", "Custom + hit", () -> cfg.customCrosshair, v -> cfg.customCrosshair = v, List.of()));
                modules.add(new ModuleDef("Vignette", "Hit flash edge", () -> cfg.attackVignette, v -> cfg.attackVignette = v, List.of()));
                modules.add(new ModuleDef("DamagePop", "Hit & kill text", () -> cfg.damagePopups, v -> cfg.damagePopups = v, List.of()));
                modules.add(new ModuleDef("Notifications", "Toggle toasts", () -> cfg.notifications, v -> cfg.notifications = v, List.of()));
                modules.add(new ModuleDef("UISounds", "Menu & cfg audio", () -> cfg.uiSounds, v -> cfg.uiSounds = v, List.of()));
                modules.add(new ModuleDef("Environment", "Time & weather", () -> cfg.environmentHud, v -> cfg.environmentHud = v, List.of()));
                modules.add(new ModuleDef("LightTheme", "Dark / Light UI", () -> cfg.lightTheme, v -> cfg.lightTheme = v,
                        List.of(SettingDef.cycle("GUI Style", () -> Lang.tr(cfg.getGuiStyle()), cfg::stepGuiStyle))));
            }
            case 1 -> { // COMBAT
                List<SettingDef> partSettings = List.of(
                        SettingDef.cycle("Shape", cfg::getParticleShape, cfg::stepParticleShape),
                        SettingDef.cycle("Color", cfg::getParticleColorMode, cfg::stepParticleColorMode),
                        SettingDef.cycle("Motion", cfg::getParticleMotion, cfg::stepParticleMotion),
                        SettingDef.cycle("Size", cfg::getParticleScaleLabel, cfg::stepParticleScale),
                        SettingDef.number("Count", () -> String.valueOf(cfg.hitParticleCount),
                                d -> { cfg.hitParticleCount = Math.max(6, Math.min(40, cfg.hitParticleCount + d * 2)); PulseConfig.save(); }),
                        SettingDef.toggle("Gravity", () -> cfg.particleGravity, v -> cfg.particleGravity = v),
                        SettingDef.cycle("Cap", () -> cfg.getQualityLabel() + " " + cfg.getMaxParticles(), cfg::stepQuality)
                );
                modules.add(new ModuleDef("HitParticles", "9 3D shapes", () -> cfg.hitParticles, v -> cfg.hitParticles = v, partSettings));
                modules.add(new ModuleDef("CritBurst", "Extra crit FX", () -> cfg.critBurst, v -> cfg.critBurst = v, partSettings));
                modules.add(new ModuleDef("KillEffect", "Starburst kill", () -> cfg.killEffect, v -> cfg.killEffect = v, partSettings));
                modules.add(new ModuleDef("TargetESP", "3D target ring", () -> cfg.targetEsp, v -> cfg.targetEsp = v,
                        List.of(SettingDef.cycle("Style", cfg::getTargetEspStyle, cfg::stepTargetEspStyle))));
                modules.add(new ModuleDef("SwordSlash", "3D neon arc", () -> cfg.swordSlash, v -> cfg.swordSlash = v,
                        List.of(SettingDef.number("Layers", () -> String.valueOf(cfg.slashLayers),
                                d -> { cfg.slashLayers = Math.max(1, Math.min(2, cfg.slashLayers + d)); PulseConfig.save(); }))));
                modules.add(new ModuleDef("HitSounds", "Combo audio", () -> cfg.hitSounds, v -> cfg.hitSounds = v,
                        List.of(SettingDef.cycle("Sound", cfg::getHitSoundName, cfg::stepHitSound))));
                modules.add(new ModuleDef("HitColor", "Damage flash", () -> cfg.hitColorFlash, v -> cfg.hitColorFlash = v, List.of()));
                modules.add(new ModuleDef("Aura", "Auto attack", () -> cfg.aura, v -> cfg.aura = v,
                        List.of(
                                SettingDef.number("Range", () -> String.format("%.1fm", cfg.auraRange),
                                        d -> { cfg.auraRange = Math.max(2.5f, Math.min(5.0f, Math.round((cfg.auraRange + d * 0.2f) * 10f) / 10f)); PulseConfig.save(); }),
                                SettingDef.cycle("Priority", cfg::getAuraPriority, cfg::stepAuraPriority),
                                SettingDef.toggle("OnlyCrits", () -> cfg.auraOnlyCrits, v -> cfg.auraOnlyCrits = v),
                                SettingDef.toggle("Players", () -> cfg.auraPlayers, v -> cfg.auraPlayers = v),
                                SettingDef.toggle("Mobs", () -> cfg.auraMobs, v -> cfg.auraMobs = v),
                                SettingDef.toggle("Animals", () -> cfg.auraAnimals, v -> cfg.auraAnimals = v)
                        )));
                modules.add(new ModuleDef("AutoTotem", "Offhand totem", () -> cfg.autoTotem, v -> cfg.autoTotem = v,
                        List.of(
                                SettingDef.number("Health", () -> String.format("%.1f", cfg.totemHealth),
                                        d -> { cfg.totemHealth = Math.max(1f, Math.min(20f, cfg.totemHealth + d * 0.5f)); PulseConfig.save(); }),
                                SettingDef.toggle("ReturnItem", () -> cfg.totemReturnItem, v -> cfg.totemReturnItem = v),
                                SettingDef.toggle("PreferPlain", () -> cfg.totemPreferPlain, v -> cfg.totemPreferPlain = v),
                                SettingDef.toggle("SkipEating", () -> cfg.totemSkipEating, v -> cfg.totemSkipEating = v)
                        )));
                modules.add(new ModuleDef("AutoCrystal", "Obsidian boom", () -> cfg.autoExplosion, v -> cfg.autoExplosion = v,
                        List.of(SettingDef.toggle("Double", () -> cfg.explosionDouble, v -> cfg.explosionDouble = v))));
            }
            case 2 -> { // WORLD
                modules.add(new ModuleDef("JumpCircles", "5 3D styles", () -> cfg.jumpCircles, v -> cfg.jumpCircles = v,
                        List.of(
                                SettingDef.cycle("Style", cfg::getCircleStyle, cfg::stepCircleStyle),
                                SettingDef.number("Speed", () -> String.format("%.1fx", cfg.circleSpeed),
                                        d -> { cfg.circleSpeed = Math.max(0.6f, Math.min(1.8f, Math.round((cfg.circleSpeed + d * 0.2f) * 10f) / 10f)); PulseConfig.save(); })
                        )));
                modules.add(new ModuleDef("JumpFX", "Jump burst", () -> cfg.jumpParticles, v -> cfg.jumpParticles = v,
                        List.of(
                                SettingDef.cycle("Pattern", cfg::getJumpPattern, cfg::stepJumpPattern),
                                SettingDef.number("Count", () -> String.valueOf(cfg.jumpParticleCount),
                                        d -> { cfg.jumpParticleCount = Math.max(6, Math.min(32, cfg.jumpParticleCount + d * 2)); PulseConfig.save(); }),
                                SettingDef.cycle("Shape", cfg::getParticleShape, cfg::stepParticleShape)
                        )));
                modules.add(new ModuleDef("Trails", "3D ribbon", () -> cfg.trails, v -> cfg.trails = v,
                        List.of(
                                SettingDef.cycle("Style", cfg::getTrailStyle, cfg::stepTrailStyle),
                                SettingDef.cycle("Length", cfg::getTrailLengthLabel, cfg::stepTrailLength)
                        )));
                modules.add(new ModuleDef("Trajectory", "Pearl / bow", () -> cfg.trajectoryPreview, v -> cfg.trajectoryPreview = v, List.of()));
                modules.add(new ModuleDef("BodyHalo", "Orbiting ring", () -> cfg.bodyGlow, v -> cfg.bodyGlow = v, List.of()));
                modules.add(new ModuleDef("ChinaHat", "3D neon cone", () -> cfg.chinaHat, v -> cfg.chinaHat = v,
                        List.of(SettingDef.cycle("Theme", () -> cfg.getTheme().displayName, cfg::stepTheme))));
                modules.add(new ModuleDef("Fireflies", "Ambient orbs", () -> cfg.fireflies, v -> cfg.fireflies = v,
                        List.of(SettingDef.cycle("Color", cfg::getParticleColorMode, cfg::stepParticleColorMode))));
                modules.add(new ModuleDef("EntityESP", "Nametags & FX", () -> cfg.entityEsp, v -> cfg.entityEsp = v,
                        List.of(
                                SettingDef.toggle("Players", () -> cfg.espPlayers, v -> cfg.espPlayers = v),
                                SettingDef.toggle("Mobs", () -> cfg.espMobs, v -> cfg.espMobs = v),
                                SettingDef.toggle("Animals", () -> cfg.espAnimals, v -> cfg.espAnimals = v),
                                SettingDef.toggle("Items", () -> cfg.espItems, v -> cfg.espItems = v),
                                SettingDef.toggle("Armor", () -> cfg.espArmor, v -> cfg.espArmor = v),
                                SettingDef.toggle("Effects", () -> cfg.espEffects, v -> cfg.espEffects = v)
                        )));
                modules.add(new ModuleDef("BlockESP", "Highlight blocks", () -> cfg.blockEsp, v -> cfg.blockEsp = v,
                        List.of(
                                SettingDef.number("Range", () -> cfg.blockEspRange + "m",
                                        d -> { cfg.blockEspRange = Math.max(16, Math.min(64, cfg.blockEspRange + d * 8)); PulseConfig.save(); }),
                                SettingDef.toggle("Chests", () -> cfg.espChests, v -> cfg.espChests = v),
                                SettingDef.toggle("Spawners", () -> cfg.espSpawners, v -> cfg.espSpawners = v),
                                SettingDef.toggle("Diamonds", () -> cfg.espDiamonds, v -> cfg.espDiamonds = v),
                                SettingDef.toggle("Debris", () -> cfg.espDebris, v -> cfg.espDebris = v),
                                SettingDef.toggle("Shulkers", () -> cfg.espShulkers, v -> cfg.espShulkers = v)
                        )));
                modules.add(new ModuleDef("Fullbright", "Gamma / NV", () -> cfg.fullbright, v -> {
                    cfg.fullbright = v;
                    if (!v && this.client != null) this.client.options.getGamma().setValue(0.5);
                }, List.of(
                        SettingDef.cycle("Mode", cfg::getFullbrightMode, cfg::stepFullbrightMode),
                        SettingDef.number("Gamma", () -> String.format("%.1f", cfg.fullbrightGamma),
                                d -> { cfg.fullbrightGamma = Math.max(1.0f, Math.min(8.0f, cfg.fullbrightGamma + d * 0.5f)); PulseConfig.save(); })
                )));
            }
            case 3 -> { // PLAYER
                modules.add(new ModuleDef("SwingAnim", "Weapon motion", () -> cfg.swingStyleIndex != 0,
                        v -> cfg.swingStyleIndex = v ? 1 : 0,
                        List.of(
                                SettingDef.cycle("Style", cfg::getSwingStyle, cfg::stepSwingStyle),
                                SettingDef.cycle("Speed", () -> cfg.getSwingSpeed() + "x", cfg::stepSwingSpeed),
                                SettingDef.number("Angle", () -> String.format("%.0f°", cfg.swingAngle),
                                        d -> { cfg.swingAngle = Math.max(0f, Math.min(360f, cfg.swingAngle + d * 5f)); PulseConfig.save(); }),
                                SettingDef.number("Tilt", () -> String.format("%.0f°", cfg.swingTilt),
                                        d -> { cfg.swingTilt = Math.max(-90f, Math.min(90f, cfg.swingTilt + d * 5f)); PulseConfig.save(); }),
                                SettingDef.number("Power", () -> String.format("%.0f", cfg.swingPower),
                                        d -> { cfg.swingPower = Math.max(1f, Math.min(10f, cfg.swingPower + d)); PulseConfig.save(); })
                        )));
                modules.add(new ModuleDef("ViewModel", "Hand offsets", () -> cfg.viewModelX != 0 || cfg.viewModelY != 0 || cfg.viewModelZ != 0,
                        v -> { if (!v) { cfg.viewModelX = 0; cfg.viewModelY = 0; cfg.viewModelZ = 0; } },
                        List.of(
                                SettingDef.number("Pos X", () -> String.format("%.2f", cfg.viewModelX),
                                        d -> { cfg.viewModelX = Math.max(-1f, Math.min(1f, Math.round((cfg.viewModelX + d * 0.05f) * 100f) / 100f)); PulseConfig.save(); }),
                                SettingDef.number("Pos Y", () -> String.format("%.2f", cfg.viewModelY),
                                        d -> { cfg.viewModelY = Math.max(-1f, Math.min(1f, Math.round((cfg.viewModelY + d * 0.05f) * 100f) / 100f)); PulseConfig.save(); }),
                                SettingDef.number("Pos Z", () -> String.format("%.2f", cfg.viewModelZ),
                                        d -> { cfg.viewModelZ = Math.max(-1f, Math.min(1f, Math.round((cfg.viewModelZ + d * 0.05f) * 100f) / 100f)); PulseConfig.save(); })
                        )));
                modules.add(new ModuleDef("SmartSprint", "Auto sprint", () -> cfg.smartSprint, v -> cfg.smartSprint = v, List.of()));
                modules.add(new ModuleDef("Zoom (C)", "Smooth FOV", () -> cfg.zoomEnabled, v -> cfg.zoomEnabled = v, List.of()));
                modules.add(new ModuleDef("AspectRatio", "Stretch screen", () -> cfg.aspectRatio, v -> cfg.aspectRatio = v,
                        List.of(SettingDef.number("Ratio", () -> String.format("%.2f", cfg.aspectRatioValue),
                                d -> { cfg.aspectRatioValue = Math.max(0.5f, Math.min(3.5f, Math.round((cfg.aspectRatioValue + d * 0.1f) * 100f) / 100f)); PulseConfig.save(); }))));
                modules.add(new ModuleDef("PenisESP", "3D meme render", () -> cfg.penisEsp, v -> cfg.penisEsp = v,
                        List.of(
                                SettingDef.toggle("OnlyOwn", () -> cfg.penisEspOnlyOwn, v -> cfg.penisEspOnlyOwn = v),
                                SettingDef.number("BallSize", () -> String.format("%.2f", cfg.penisEspBallSize),
                                        d -> { cfg.penisEspBallSize = Math.max(0.1f, Math.min(0.5f, Math.round((cfg.penisEspBallSize + d * 0.05f) * 100f) / 100f)); PulseConfig.save(); }),
                                SettingDef.number("OwnSize", () -> String.format("%.2f", cfg.penisEspSize),
                                        d -> { cfg.penisEspSize = Math.max(0.1f, Math.min(3.0f, Math.round((cfg.penisEspSize + d * 0.1f) * 100f) / 100f)); PulseConfig.save(); }),
                                SettingDef.number("OtherSize", () -> String.format("%.2f", cfg.penisEspOtherSize),
                                        d -> { cfg.penisEspOtherSize = Math.max(0.1f, Math.min(3.0f, Math.round((cfg.penisEspOtherSize + d * 0.1f) * 100f) / 100f)); PulseConfig.save(); }),
                                SettingDef.number("Gradation", () -> String.valueOf(cfg.penisEspGradation),
                                        d -> { cfg.penisEspGradation = Math.max(8, Math.min(32, cfg.penisEspGradation + d * 2)); PulseConfig.save(); }),
                                SettingDef.cycle("Colors", () -> Lang.tr(cfg.getPenisColorPreset()), cfg::stepPenisColorPreset)
                        )));
                modules.add(new ModuleDef("Skeleton", "3D bone ESP", () -> cfg.skeletonEsp, v -> cfg.skeletonEsp = v,
                        List.of(
                                SettingDef.toggle("ShowSelf", () -> cfg.skeletonShowSelf, v -> cfg.skeletonShowSelf = v),
                                SettingDef.number("Thickness", () -> String.format("%.3f", cfg.skeletonWidth),
                                        d -> { cfg.skeletonWidth = Math.max(0.012f, Math.min(0.06f, Math.round((cfg.skeletonWidth + d * 0.004f) * 1000f) / 1000f)); PulseConfig.save(); }),
                                SettingDef.cycle("Colors", () -> Lang.tr(cfg.getSkeletonColorPreset()), cfg::stepSkeletonColorPreset)
                        )));
                modules.add(new ModuleDef("Tracers", "3D player lines", () -> cfg.tracers, v -> cfg.tracers = v,
                        List.of(
                                SettingDef.number("Height", () -> String.format("%.1f", cfg.tracersHeight),
                                        d -> { cfg.tracersHeight = Math.max(0.0f, Math.min(2.0f, Math.round((cfg.tracersHeight + d * 0.2f) * 10f) / 10f)); PulseConfig.save(); }),
                                SettingDef.number("Thickness", () -> String.format("%.3f", cfg.tracersWidth),
                                        d -> { cfg.tracersWidth = Math.max(0.006f, Math.min(0.04f, Math.round((cfg.tracersWidth + d * 0.004f) * 1000f) / 1000f)); PulseConfig.save(); }),
                                SettingDef.cycle("Colors", () -> Lang.tr(cfg.getTracerColorPreset()), cfg::stepTracerColorPreset)
                        )));
                modules.add(new ModuleDef("HandsGlow", "1st-person aura", () -> cfg.handsGlow, v -> cfg.handsGlow = v,
                        List.of(SettingDef.number("Opacity", () -> String.format("%.0f%%", cfg.handsGlowOpacity * 100f),
                                d -> { cfg.handsGlowOpacity = Math.max(0.1f, Math.min(1.0f, Math.round((cfg.handsGlowOpacity + d * 0.1f) * 10f) / 10f)); PulseConfig.save(); }))));
                modules.add(new ModuleDef("Removals", "Clear effects", () -> cfg.removals, v -> cfg.removals = v,
                        List.of(
                                SettingDef.toggle("Nausea", () -> cfg.remNausea, v -> cfg.remNausea = v),
                                SettingDef.toggle("Blindness", () -> cfg.remBlindness, v -> cfg.remBlindness = v),
                                SettingDef.toggle("Darkness", () -> cfg.remDarkness, v -> cfg.remDarkness = v)
                        )));
                modules.add(new ModuleDef("AntiAFK", "Micro jitter", () -> cfg.antiAfk, v -> cfg.antiAfk = v,
                        List.of(SettingDef.number("Interval", () -> cfg.antiAfkInterval + "t",
                                d -> { cfg.antiAfkInterval = Math.max(20, Math.min(200, cfg.antiAfkInterval + d * 20)); PulseConfig.save(); }))));
            }
            case 4 -> { // WINTER
                modules.add(new ModuleDef("WinterMode", "Global theme", () -> cfg.winterMode, v -> cfg.winterMode = v,
                        List.of(SettingDef.cycle("Theme", () -> cfg.getTheme().displayName, cfg::stepTheme))));
                modules.add(new ModuleDef("WorldSnow", "3D snowflakes", () -> cfg.worldSnow, v -> cfg.worldSnow = v,
                        List.of(SettingDef.cycle("Cap", () -> cfg.getQualityLabel() + " " + cfg.getMaxParticles(), cfg::stepQuality))));
                modules.add(new ModuleDef("GUISnow", "Menu snowfall", () -> cfg.hudSnow, v -> cfg.hudSnow = v, List.of()));
                modules.add(new ModuleDef("Garland", "Twinkle lights", () -> cfg.garland, v -> cfg.garland = v, List.of()));
                modules.add(new ModuleDef("WinterNight", "Forced night", () -> cfg.customNight, v -> cfg.customNight = v, List.of()));
                modules.add(new ModuleDef("CornerMascot", "Santa anime girl", () -> cfg.cornerMascot, v -> cfg.cornerMascot = v,
                        List.of(
                                SettingDef.cycle("Corner", cfg::getMascotCorner, cfg::stepMascotCorner),
                                SettingDef.number("Size", () -> cfg.mascotSize + "px",
                                        d -> { cfg.mascotSize = Math.max(44, Math.min(116, cfg.mascotSize + d * 8)); PulseConfig.save(); }),
                                SettingDef.toggle("Frame", () -> cfg.mascotFrame, v -> cfg.mascotFrame = v),
                                SettingDef.toggle("Bobbing", () -> cfg.mascotBob, v -> cfg.mascotBob = v)
                        )));
                modules.add(new ModuleDef("ConfigMgr", "Save / load cfg", () -> true, v -> {},
                        List.of(
                                SettingDef.cycle("Profile", ConfigManager::getActiveName, ConfigManager::stepProfile),
                                SettingDef.toggle("Save Now", () -> false, v -> {
                                    boolean ok = ConfigManager.saveProfile(ConfigManager.getActiveName());
                                    if (ok) PulseSounds.playUi(PulseSounds.CONFIG_SAVE, 0.6f);
                                    if (cfg.notifications) NotificationManager.pushToggle("Saved " + ConfigManager.getActiveName(), ok);
                                }),
                                SettingDef.toggle("Load Now", () -> false, v -> {
                                    boolean ok = ConfigManager.loadProfile(ConfigManager.getActiveName());
                                    if (ok) PulseSounds.playUi(PulseSounds.CONFIG_LOAD, 0.6f);
                                    if (cfg.notifications) NotificationManager.pushToggle("Loaded " + ConfigManager.getActiveName(), ok);
                                    rebuildModules();
                                })
                        )));
            }
        }
    }

    private Rect langBtnRect() { return new Rect(panelX + 10, panelY + panelH - 74, sidebarW - 20, 18); }
    private Rect themeBtnRect() { return new Rect(panelX + 10, panelY + panelH - 50, sidebarW - 20, 20); }
    private Rect resetBtnRect() { return new Rect(panelX + 10, panelY + panelH - 26, sidebarW - 20, 18); }

    private int contentX() { return panelX + sidebarW + 10; }
    private int contentW() {
        return panelW - sidebarW - 20 - (selectedModule != null ? drawerW + 8 : 0);
    }

    private Rect moduleCardRect(int idx) {
        int cols = (selectedModule != null) ? 1 : 2;
        int cw = contentW();
        int gap = 8;
        int cardW = (cw - gap * (cols - 1)) / cols;
        int cardH = 38;
        int col = idx % cols;
        int row = idx / cols;
        return new Rect(contentX() + col * (cardW + gap), panelY + 42 + row * (cardH + 6), cardW, cardH);
    }

    private Rect drawerRect() { return new Rect(panelX + panelW - drawerW - 10, panelY + 42, drawerW, panelH - 52); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        PulseConfig cfg = PulseConfig.INSTANCE;
        Theme theme = cfg.getTheme();

        // Dark frosted backdrop
        ctx.fill(0, 0, this.width, this.height, 0x24050812);

        if (cfg.winterMode && cfg.hudSnow) {
            double time = System.currentTimeMillis() / 900.0;
            for (Snowflake s : snowflakes) {
                s.y += s.speed;
                s.x += (float) Math.sin(time + s.sway) * 0.35f;
                if (s.y > this.height) { s.y = -4; s.x = random.nextFloat() * this.width; }
                int sz = Math.max(1, Math.round(s.size));
                RenderUtil.fillRoundedRect(ctx, Math.round(s.x), Math.round(s.y), sz, sz, sz / 2, 0xCCFFFFFF);
            }
        }

        // Main Pulse window
        String guiStyle = cfg.getGuiStyle();
        boolean isSoft = "SoftGlass".equals(guiStyle);
        if (isSoft) {
            RenderUtil.drawSoftGlassCard(ctx, panelX, panelY, panelW, panelH, 15, cfg.lightTheme, theme.primary);
        } else if ("Solid".equals(guiStyle)) {
            RenderUtil.drawGlassCard(ctx, panelX, panelY, panelW, panelH, 10, cfg.lightTheme ? 0xEDF0F5FC : 0xEC0C111E, RenderUtil.withAlpha(theme.primary, 155), theme.primary);
        } else {
            RenderUtil.drawGlassCard(ctx, panelX, panelY, panelW, panelH, 12, cfg.lightTheme ? 0x8AEAF0FA : 0x7A0B101D, RenderUtil.withAlpha(theme.primary, 130), theme.primary);
        }
        // Sidebar surface
        RenderUtil.fillRoundedRect(ctx, panelX + 2, panelY + 2, sidebarW - 2, panelH - 4, isSoft ? 13 : 10, isSoft ? (cfg.lightTheme ? 0x38FFFFFF : 0x260A1020) : 0x42080C17);
        ctx.fill(panelX + sidebarW, panelY + 10, panelX + sidebarW + 1, panelY + panelH - 10, 0x22FFFFFF);

        // macOS subtle window dots + brand
        RenderUtil.fillRoundedRect(ctx, panelX + 12, panelY + 12, 6, 6, 3, 0xFFFF5F57);
        RenderUtil.fillRoundedRect(ctx, panelX + 22, panelY + 12, 6, 6, 3, 0xFFFEBC2E);
        RenderUtil.fillRoundedRect(ctx, panelX + 32, panelY + 12, 6, 6, 3, 0xFF28C840);
        ctx.drawText(this.textRenderer, "PULSE", panelX + 14, panelY + 26, 0xFFFFFFFF, false);
        ctx.drawText(this.textRenderer, "v5.0", panelX + 52, panelY + 26, theme.primary, false);

        if (cfg.winterMode && cfg.garland) {
            RenderUtil.drawGarland(ctx, panelX + sidebarW + 10, panelY + 32, panelW - sidebarW - 20, 24);
        } else {
            ctx.fill(panelX + sidebarW + 12, panelY + 34, panelX + panelW - 12, panelY + 35, 0x20FFFFFF);
        }

        // Sidebar category tabs
        for (int i = 0; i < CATEGORIES.length; i++) {
            boolean active = (i == activeCat);
            int ty = panelY + 50 + i * 28;
            int tx = panelX + 8;
            int tw = sidebarW - 16;
            boolean hov = mouseX >= tx && mouseX <= tx + tw && mouseY >= ty && mouseY <= ty + 22;

            if (active) {
                RenderUtil.fillRoundedGradientH(ctx, tx, ty, tw, 22, 6, RenderUtil.withAlpha(theme.primary, 95), RenderUtil.withAlpha(theme.secondary, 35));
                RenderUtil.fillRoundedRect(ctx, tx, ty + 4, 3, 14, 1, theme.primary);
            } else if (hov) {
                RenderUtil.fillRoundedRect(ctx, tx, ty, tw, 22, 6, 0x1AFFFFFF);
            }
            ctx.drawText(this.textRenderer, CAT_ICONS[i], tx + 10, ty + 7, active ? 0xFFFFFFFF : theme.secondary, false);
            ctx.drawText(this.textRenderer, Lang.tr(CATEGORIES[i]), tx + 24, ty + 7, active ? 0xFFFFFFFF : 0xFFAAB4C8, false);
        }

        // Live FX Counter in sidebar
        String fxInfo = "FX: " + CombatEffects.CUSTOM_PARTICLES.size() + "/" + cfg.getMaxParticles();
        ctx.drawText(this.textRenderer, fxInfo, panelX + 14, panelY + panelH - 88, 0xFF9AA8C4, false);
        Rect lb = langBtnRect();
        RenderUtil.fillRoundedRect(ctx, lb.x(), lb.y(), lb.w(), lb.h(), 5, lb.contains(mouseX, mouseY) ? RenderUtil.withAlpha(theme.secondary, 95) : 0x26FFFFFF);
        String lTxt = cfg.russianUi ? "RU / en" : "EN / ru";
        ctx.drawText(this.textRenderer, lTxt, lb.x() + (lb.w() - this.textRenderer.getWidth(lTxt)) / 2, lb.y() + 5, 0xFFFFFFFF, false);

        // Theme chip
        Rect tb = themeBtnRect();
        RenderUtil.fillRoundedRect(ctx, tb.x(), tb.y(), tb.w(), tb.h(), 5, RenderUtil.withAlpha(theme.primary, tb.contains(mouseX, mouseY) ? 80 : 48));
        RenderUtil.drawRoundedBorder(ctx, tb.x(), tb.y(), tb.w(), tb.h(), 5, RenderUtil.withAlpha(theme.primary, 150));
        RenderUtil.fillRoundedRect(ctx, tb.x() + 5, tb.y() + 6, 8, 8, 4, theme.primary);
        String tName = theme.displayName.length() > 10 ? theme.displayName.substring(0, 10) : theme.displayName;
        ctx.drawText(this.textRenderer, tName, tb.x() + 17, tb.y() + 6, 0xFFFFFFFF, false);

        // Reset button
        Rect rb = resetBtnRect();
        RenderUtil.fillRoundedRect(ctx, rb.x(), rb.y(), rb.w(), rb.h(), 5, rb.contains(mouseX, mouseY) ? 0x33FF4D6D : 0x18FFFFFF);
        String rst = Lang.tr("reset");
        ctx.drawText(this.textRenderer, rst, rb.x() + (rb.w() - this.textRenderer.getWidth(rst)) / 2, rb.y() + 5, 0xFFDDE4F0, false);

        // Top header bar
        int enabledCount = 0;
        for (ModuleDef m : modules) if (m.getter().getAsBoolean()) enabledCount++;
        String header = Lang.tr(CATEGORIES[activeCat]) + "  (" + enabledCount + "/" + modules.size() + ")";
        ctx.drawText(this.textRenderer, header, panelX + sidebarW + 14, panelY + 14, 0xFFFFFFFF, false);

        String hint = Lang.tr("hint");
        ctx.drawText(this.textRenderer, hint, panelX + panelW - this.textRenderer.getWidth(hint) - 14, panelY + 14, 0xFF7D8AA5, false);

        // Module cards
        for (int i = 0; i < modules.size(); i++) {
            ModuleDef m = modules.get(i);
            Rect r = moduleCardRect(i);
            if (r.y() + r.h() > panelY + panelH - 8) continue;

            boolean enabled = m.getter().getAsBoolean();
            boolean hov = r.contains(mouseX, mouseY);
            boolean sel = (m == selectedModule);

            int bg = isSoft
                    ? (enabled ? RenderUtil.withAlpha(theme.primary, hov ? 68 : 48) : (hov ? 0x32FFFFFF : 0x1EFFFFFF))
                    : (enabled ? RenderUtil.withAlpha(theme.primary, hov ? 54 : 36) : (hov ? 0x22FFFFFF : 0x12FFFFFF));
            int brd = sel ? theme.secondary : (isSoft ? RenderUtil.withAlpha(0xFFFFFF, enabled ? 115 : 52) : (enabled ? RenderUtil.withAlpha(theme.primary, 165) : 0x24FFFFFF));
            int cardRad = isSoft ? 10 : 7;
            RenderUtil.fillRoundedRect(ctx, r.x(), r.y(), r.w(), r.h(), cardRad, bg);
            RenderUtil.drawRoundedBorder(ctx, r.x(), r.y(), r.w(), r.h(), cardRad, brd);

            // Title & subtitle
            ctx.drawText(this.textRenderer, m.name(), r.x() + 9, r.y() + 8, enabled ? 0xFFFFFFFF : 0xFFD0D8E8, false);
            ctx.drawText(this.textRenderer, Lang.tr(m.subtitle()), r.x() + 9, r.y() + 21, 0xFFB0BCD4, false);

            // "..." settings indicator for modules with RMB settings
            if (!m.settings().isEmpty()) {
                int bx = r.x() + r.w() - 48, by = r.y() + 12;
                RenderUtil.fillRoundedRect(ctx, bx, by, 16, 13, 4, sel ? theme.secondary : 0x28FFFFFF);
                ctx.drawText(this.textRenderer, "...", bx + 4, by + 2, sel ? 0xFF0A0E1A : 0xFFE5ECFF, false);
            }

            // Sleek pill switch
            int swX = r.x() + r.w() - 28, swY = r.y() + 14;
            if (enabled) {
                RenderUtil.fillRoundedGradientH(ctx, swX, swY, 20, 10, 5, theme.primary, theme.secondary);
                RenderUtil.fillRoundedRect(ctx, swX + 11, swY + 2, 6, 6, 3, 0xFFFFFFFF);
            } else {
                RenderUtil.fillRoundedRect(ctx, swX, swY, 20, 10, 5, 0x55202636);
                RenderUtil.fillRoundedRect(ctx, swX + 2, swY + 2, 6, 6, 3, 0xFFAAB4C8);
            }
        }

        // Right-side Settings Drawer (opened via RMB!)
        if (selectedModule != null) {
            renderDrawer(ctx, mouseX, mouseY, theme);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderDrawer(DrawContext ctx, int mouseX, int mouseY, Theme theme) {
        Rect d = drawerRect();
        boolean isSoftD = "SoftGlass".equals(PulseConfig.INSTANCE.getGuiStyle());
        RenderUtil.fillRoundedRect(ctx, d.x(), d.y(), d.w(), d.h(), isSoftD ? 11 : 8, isSoftD ? (PulseConfig.INSTANCE.lightTheme ? 0x62F3F7FF : 0x5A0E1526) : 0x8C090D18);
        RenderUtil.drawRoundedBorder(ctx, d.x(), d.y(), d.w(), d.h(), isSoftD ? 11 : 8, isSoftD ? 0x68FFFFFF : RenderUtil.withAlpha(theme.secondary, 175));

        ctx.drawText(this.textRenderer, selectedModule.name(), d.x() + 10, d.y() + 10, theme.secondary, false);
        ctx.drawText(this.textRenderer, "x", d.x() + d.w() - 15, d.y() + 9, 0xFFB8C4DA, false);
        ctx.fill(d.x() + 8, d.y() + 24, d.x() + d.w() - 8, d.y() + 25, 0x26FFFFFF);

        List<SettingDef> list = selectedModule.settings();
        if (list.isEmpty()) {
            ctx.drawText(this.textRenderer, Lang.tr("no_opts"), d.x() + 12, d.y() + 36, 0xFF7D8AA5, false);
            return;
        }

        int sy = d.y() + 32;
        for (SettingDef s : list) {
            if (sy + 28 > d.y() + d.h() - 6) break;
            ctx.drawText(this.textRenderer, Lang.tr(s.label()), d.x() + 10, sy + 2, 0xFFDCE4F2, false);

            if ("BOOL".equals(s.kind())) {
                boolean on = s.boolGet().getAsBoolean();
                int swX = d.x() + d.w() - 30, swY = sy + 1;
                if (on) {
                    RenderUtil.fillRoundedGradientH(ctx, swX, swY, 20, 10, 5, theme.primary, theme.secondary);
                    RenderUtil.fillRoundedRect(ctx, swX + 11, swY + 2, 6, 6, 3, 0xFFFFFFFF);
                } else {
                    RenderUtil.fillRoundedRect(ctx, swX, swY, 20, 10, 5, 0x55202636);
                    RenderUtil.fillRoundedRect(ctx, swX + 2, swY + 2, 6, 6, 3, 0xFFAAB4C8);
                }
                sy += 24;
            } else {
                // Mode / Number stepper row:  <  Value  >
                int rx = d.x() + 10, ry = sy + 14, rw = d.w() - 20, rh = 16;
                RenderUtil.fillRoundedRect(ctx, rx, ry, rw, rh, 4, 0x20FFFFFF);
                RenderUtil.drawRoundedBorder(ctx, rx, ry, rw, rh, 4, 0x2AFFFFFF);

                RenderUtil.fillRoundedRect(ctx, rx + 1, ry + 1, 16, rh - 2, 3, mouseX >= rx && mouseX <= rx + 17 && mouseY >= ry && mouseY <= ry + rh ? RenderUtil.withAlpha(theme.primary, 130) : 0x22FFFFFF);
                ctx.drawText(this.textRenderer, "<", rx + 6, ry + 4, 0xFFFFFFFF, false);

                RenderUtil.fillRoundedRect(ctx, rx + rw - 17, ry + 1, 16, rh - 2, 3, mouseX >= rx + rw - 17 && mouseX <= rx + rw && mouseY >= ry && mouseY <= ry + rh ? RenderUtil.withAlpha(theme.primary, 130) : 0x22FFFFFF);
                ctx.drawText(this.textRenderer, ">", rx + rw - 11, ry + 4, 0xFFFFFFFF, false);

                String val = s.valGet().get();
                ctx.drawText(this.textRenderer, val, rx + (rw - this.textRenderer.getWidth(val)) / 2, ry + 4, theme.primary, false);
                sy += 36;
            }
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();
        PulseConfig cfg = PulseConfig.INSTANCE;

        // 1. Sidebar categories
        for (int i = 0; i < CATEGORIES.length; i++) {
            int ty = panelY + 50 + i * 28;
            if (mx >= panelX + 8 && mx <= panelX + sidebarW - 8 && my >= ty && my <= ty + 22) {
                activeCat = i;
                selectedModule = null;
                rebuildModules();
                return true;
            }
        }

        // 2. Theme switcher & Reset
        if (langBtnRect().contains(mx, my)) {
            cfg.russianUi = !cfg.russianUi;
            PulseConfig.save();
            return true;
        }
        if (themeBtnRect().contains(mx, my)) {
            cfg.stepTheme(button == 1 ? -1 : 1);
            return true;
        }
        if (resetBtnRect().contains(mx, my)) {
            cfg.resetDefaults();
            selectedModule = null;
            rebuildModules();
            return true;
        }

        // 3. Settings Drawer clicks
        if (selectedModule != null) {
            Rect d = drawerRect();
            if (d.contains(mx, my)) {
                if (mx >= d.x() + d.w() - 22 && my <= d.y() + 24) {
                    selectedModule = null;
                    return true;
                }
                int sy = d.y() + 32;
                for (SettingDef s : selectedModule.settings()) {
                    if (sy + 28 > d.y() + d.h() - 6) break;
                    if ("BOOL".equals(s.kind())) {
                        if (my >= sy - 2 && my <= sy + 18) {
                            s.boolSet().accept(!s.boolGet().getAsBoolean());
                            PulseConfig.save();
                            return true;
                        }
                        sy += 24;
                    } else {
                        int rx = d.x() + 10, ry = sy + 14, rw = d.w() - 20, rh = 16;
                        if (my >= ry && my <= ry + rh) {
                            if (mx >= rx && mx <= rx + 22) { s.stepper().accept(-1); PulseSounds.playUi(PulseSounds.SWITCH_LEFT, 0.45f); return true; }
                            if (mx >= rx + rw - 22 && mx <= rx + rw) { s.stepper().accept(1); PulseSounds.playUi(PulseSounds.SWITCH_RIGHT, 0.45f); return true; }
                            // Clicking center steps forward
                            if (mx >= rx && mx <= rx + rw) { s.stepper().accept(button == 1 ? -1 : 1); return true; }
                        }
                        sy += 36;
                    }
                }
                return true;
            }
        }

        // 4. Module cards: LMB = Toggle, RMB (or "..." badge) = Open Settings Drawer!
        for (int i = 0; i < modules.size(); i++) {
            ModuleDef m = modules.get(i);
            Rect r = moduleCardRect(i);
            if (r.y() + r.h() > panelY + panelH - 8) continue;
            if (r.contains(mx, my)) {
                boolean hitDots = !m.settings().isEmpty()
                        && mx >= r.x() + r.w() - 50 && mx <= r.x() + r.w() - 31
                        && my >= r.y() + 8 && my <= r.y() + 28;
                if (button == 1 || hitDots) {
                    if (m.settings().isEmpty()) { PulseSounds.playUi(PulseSounds.NO_SETTINGS, 0.45f); }
                    else { boolean opening = (selectedModule != m); selectedModule = opening ? m : null; PulseSounds.playUi(opening ? PulseSounds.SETTINGS_OPEN : PulseSounds.SETTINGS_CLOSE, 0.5f); }
                } else {
                    boolean nv = !m.getter().getAsBoolean();
                    m.setter().accept(nv);
                    if (PulseConfig.INSTANCE.notifications) NotificationManager.pushToggle(m.name(), nv);
                    PulseSounds.playToggle(nv);
                    PulseConfig.save();
                }
                return true;
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public void close() {
        if (selectedModule != null) {
            selectedModule = null;
            return;
        }
        PulseConfig.save();
        super.close();
    }

    @Override
    public boolean shouldPause() { return false; }
}
