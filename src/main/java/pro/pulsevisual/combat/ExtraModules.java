package pro.pulsevisual.combat;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import pro.pulsevisual.config.PulseConfig;

import java.util.Comparator;
import java.util.Random;
import java.util.stream.StreamSupport;

public final class ExtraModules {
    private static final Random RANDOM = new Random();

    // AutoTotem state
    private static int savedTotemSlot = -1;
    private static long lastTotemSwapMs = 0L;

    // AntiAFK state
    private static int afkTick = 0;

    // AutoExplosion state
    private static BlockPos explosionPos = null;
    private static int explosionTick = 0;
    private static boolean wasUsePressed = false;

    private ExtraModules() {}

    public static void reset() {
        savedTotemSlot = -1;
        afkTick = 0;
        explosionPos = null;
        explosionTick = 0;
    }

    public static void onClientTick(MinecraftClient client) {
        if (client.player == null || client.world == null || client.interactionManager == null) return;
        PulseConfig cfg = PulseConfig.INSTANCE;

        // 1. Removals (tick-safe)
        if (cfg.removals) {
            if (cfg.remNausea && client.player.hasStatusEffect(StatusEffects.NAUSEA)) client.player.removeStatusEffect(StatusEffects.NAUSEA);
            if (cfg.remBlindness && client.player.hasStatusEffect(StatusEffects.BLINDNESS)) client.player.removeStatusEffect(StatusEffects.BLINDNESS);
            if (cfg.remDarkness && client.player.hasStatusEffect(StatusEffects.DARKNESS)) client.player.removeStatusEffect(StatusEffects.DARKNESS);
        }

        // 2. AntiAFK
        if (cfg.antiAfk) {
            afkTick++;
            if (afkTick >= Math.max(20, cfg.antiAfkInterval)) {
                afkTick = 0;
                float yaw = client.player.getYaw() + (RANDOM.nextFloat() - 0.5f) * 4.0f;
                float pitch = MathHelper.clamp(client.player.getPitch() + (RANDOM.nextFloat() - 0.5f) * 2.0f, -90f, 90f);
                client.player.setYaw(yaw);
                client.player.setPitch(pitch);
                if (client.player.isOnGround() && RANDOM.nextBoolean()) {
                    client.player.jump();
                }
            }
        } else {
            afkTick = 0;
        }

        // 3. AutoTotem
        if (cfg.autoTotem) {
            handleAutoTotem(client, cfg);
        } else {
            savedTotemSlot = -1;
        }

        // 4. AutoExplosion (detect obsidian placement on RMB)
        if (cfg.autoExplosion) {
            handleAutoExplosion(client, cfg);
        } else {
            explosionPos = null;
            explosionTick = 0;
        }

        // 5. Aura (clean 1.21.11)
        if (cfg.aura) {
            handleAura(client, cfg);
        }
    }

    private static void handleAutoTotem(MinecraftClient client, PulseConfig cfg) {
        long now = System.currentTimeMillis();
        if (now - lastTotemSwapMs < 350L) return;
        if (cfg.totemSkipEating && client.player.isUsingItem() && client.player.getActiveItem().get(DataComponentTypes.FOOD) != null) return;

        float hp = client.player.getHealth() + client.player.getAbsorptionAmount();
        ItemStack offhand = client.player.getOffHandStack();
        boolean holdingTotem = !offhand.isEmpty() && offhand.isOf(Items.TOTEM_OF_UNDYING);

        if (hp <= cfg.totemHealth) {
            if (holdingTotem && (!cfg.totemPreferPlain || !offhand.hasGlint())) return;
            int slot = findTotemSlot(client, cfg.totemPreferPlain);
            if (slot == -1 && !holdingTotem) slot = findTotemSlot(client, false);
            if (slot != -1) {
                if (cfg.totemReturnItem && savedTotemSlot == -1 && !offhand.isEmpty()) savedTotemSlot = slot;
                swapToOffhand(client, slot);
                lastTotemSwapMs = now;
            }
        } else if (hp >= cfg.totemHealth + 1.0f && cfg.totemReturnItem && savedTotemSlot != -1 && (offhand.isEmpty() || holdingTotem)) {
            swapToOffhand(client, savedTotemSlot);
            savedTotemSlot = -1;
            lastTotemSwapMs = now;
        }
    }

    private static int findTotemSlot(MinecraftClient client, boolean plainOnly) {
        for (int i = 0; i < 36; i++) {
            ItemStack st = client.player.getInventory().getStack(i);
            if (st.isOf(Items.TOTEM_OF_UNDYING) && (!plainOnly || !st.hasGlint())) return i;
        }
        return -1;
    }

    private static void swapToOffhand(MinecraftClient client, int invSlot) {
        int syncId = client.player.playerScreenHandler.syncId;
        int screenSlot = invSlot < 9 ? invSlot + 36 : invSlot;
        client.interactionManager.clickSlot(syncId, screenSlot, 40, SlotActionType.SWAP, client.player);
    }

    private static void handleAutoExplosion(MinecraftClient client, PulseConfig cfg) {
        boolean useDown = client.options.useKey.isPressed();
        if (useDown && !wasUsePressed && client.player.getMainHandStack().isOf(Items.OBSIDIAN)
                && client.crosshairTarget instanceof BlockHitResult hit) {
            explosionPos = hit.getBlockPos().offset(hit.getSide());
            explosionTick = 0;
        }
        wasUsePressed = useDown;

        if (explosionPos == null) return;
        if (!client.world.getBlockState(explosionPos).isOf(Blocks.OBSIDIAN)) {
            explosionPos = null;
            return;
        }

        if (explosionTick == 1 || (cfg.explosionDouble && explosionTick == 5)) {
            int crystalSlot = -1;
            for (int i = 0; i < 9; i++) {
                if (client.player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) { crystalSlot = i; break; }
            }
            if (crystalSlot != -1) {
                int prev = client.player.getInventory().getSelectedSlot();
                client.player.getInventory().setSelectedSlot(crystalSlot);
                Vec3d center = explosionPos.toCenterPos();
                client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, new BlockHitResult(center, Direction.UP, explosionPos, false));
                client.player.swingHand(Hand.MAIN_HAND);
                client.player.getInventory().setSelectedSlot(prev);
            }
        }

        for (EndCrystalEntity crystal : client.world.getEntitiesByClass(EndCrystalEntity.class, new Box(explosionPos.up()).expand(0.6), c -> true)) {
            if (explosionTick >= 3) {
                client.interactionManager.attackEntity(client.player, crystal);
                client.player.swingHand(Hand.MAIN_HAND);
                if (!cfg.explosionDouble || explosionTick >= 7) {
                    explosionPos = null;
                    return;
                }
            }
        }

        explosionTick++;
        if (explosionTick > (cfg.explosionDouble ? 8 : 5)) explosionPos = null;
    }

    private static void handleAura(MinecraftClient client, PulseConfig cfg) {
        if (client.currentScreen != null) return;
        double range = cfg.auraRange;
        double rangeSq = range * range;
        Vec3d eye = client.player.getEyePos();
        Vec3d look = client.player.getRotationVec(1.0f);

        Comparator<LivingEntity> cmp = switch (cfg.getAuraPriority()) {
            case "Health" -> Comparator.comparingDouble(LivingEntity::getHealth);
            case "Angle" -> Comparator.comparingDouble(e -> Math.acos(MathHelper.clamp(
                    look.dotProduct(e.getBoundingBox().getCenter().subtract(eye).normalize()), -1.0, 1.0)));
            default -> Comparator.comparingDouble(e -> e.squaredDistanceTo(client.player));
        };

        LivingEntity target = StreamSupport.stream(client.world.getEntities().spliterator(), false)
                .filter(e -> e instanceof LivingEntity)
                .map(e -> (LivingEntity) e)
                .filter(e -> e != client.player && e.isAlive() && e.squaredDistanceTo(client.player) <= rangeSq)
                .filter(e -> (e instanceof PlayerEntity && cfg.auraPlayers)
                        || (e instanceof HostileEntity && cfg.auraMobs)
                        || (e instanceof AnimalEntity && cfg.auraAnimals))
                .min(cmp)
                .orElse(null);

        if (target == null) return;
        CombatEffects.lastTarget = target;
        CombatEffects.lastTargetTimeMs = System.currentTimeMillis();

        if (client.player.getAttackCooldownProgress(0.5f) < 0.92f) return;
        if (cfg.auraOnlyCrits && !client.player.isOnGround() && client.player.fallDistance <= 0.0f) return;

        client.interactionManager.attackEntity(client.player, target);
        client.player.swingHand(Hand.MAIN_HAND);
        CombatEffects.onPlayerAttack(client, target);
    }
}
