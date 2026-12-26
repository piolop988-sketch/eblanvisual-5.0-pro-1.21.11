package pro.pulsevisual.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import pro.pulsevisual.config.PulseConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class BlockEspManager {
    public record FoundBlock(BlockPos pos, int color) {}

    public static final List<FoundBlock> FOUND_BLOCKS = new CopyOnWriteArrayList<>();
    private static ExecutorService executor;
    private static int tickCounter = 0;

    private BlockEspManager() {}

    private static ExecutorService getExecutor() {
        if (executor == null || executor.isShutdown()) {
            executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "PulseVisual-BlockESP");
                t.setDaemon(true);
                return t;
            });
        }
        return executor;
    }

    public static void clear() {
        FOUND_BLOCKS.clear();
        tickCounter = 0;
    }

    public static void onClientTick(MinecraftClient client) {
        PulseConfig cfg = PulseConfig.INSTANCE;
        if (!cfg.blockEsp || client.player == null || client.world == null) {
            if (!FOUND_BLOCKS.isEmpty()) FOUND_BLOCKS.clear();
            tickCounter = 0;
            return;
        }
        if (tickCounter++ % 18 != 0) return;

        final BlockPos center = client.player.getBlockPos();
        final int range = Math.max(12, Math.min(64, cfg.blockEspRange));
        final boolean chests = cfg.espChests;
        final boolean spawners = cfg.espSpawners;
        final boolean diamonds = cfg.espDiamonds;
        final boolean debris = cfg.espDebris;
        final boolean shulkers = cfg.espShulkers;

        if (!chests && !spawners && !diamonds && !debris && !shulkers) {
            FOUND_BLOCKS.clear();
            return;
        }

        getExecutor().submit(() -> {
            try {
                if (client.world == null) return;
                List<FoundBlock> results = new ArrayList<>(128);
                BlockPos.Mutable mut = new BlockPos.Mutable();
                int minY = client.world.getBottomY();
                int maxY = client.world.getTopYInclusive();
                int maxResults = 320;

                for (int x = center.getX() - range; x <= center.getX() + range && results.size() < maxResults; x++) {
                    for (int z = center.getZ() - range; z <= center.getZ() + range && results.size() < maxResults; z++) {
                        if (!client.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
                        for (int y = minY; y < maxY && results.size() < maxResults; y++) {
                            Block b = client.world.getBlockState(mut.set(x, y, z)).getBlock();
                            int col = matchColor(b, chests, spawners, diamonds, debris, shulkers);
                            if (col != 0) {
                                results.add(new FoundBlock(mut.toImmutable(), col));
                            }
                        }
                    }
                }
                FOUND_BLOCKS.clear();
                FOUND_BLOCKS.addAll(results);
            } catch (Exception ignored) {
            }
        });
    }

    private static int matchColor(Block b, boolean chests, boolean spawners, boolean diamonds, boolean debris, boolean shulkers) {
        if (chests && (b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.BARREL)) return 0xFFFFB74D;
        if (chests && b == Blocks.ENDER_CHEST) return 0xFFB388FF;
        if (spawners && b == Blocks.SPAWNER) return 0xFFFF4D6D;
        if (diamonds && (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE)) return 0xFF4CE8FF;
        if (debris && b == Blocks.ANCIENT_DEBRIS) return 0xFFFF8A65;
        if (shulkers && b instanceof ShulkerBoxBlock) return 0xFFE066FF;
        return 0;
    }
}
