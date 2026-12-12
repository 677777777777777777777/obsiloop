package pl.obsiloop;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import java.net.URI;
import java.net.http.*;
import java.util.*;

public class Bot {
    public boolean enabled;
    private Vec3d look;
    private long lastFrame;
    private int wait, noObsidian, homeTimer = -1;
    private World lastWorld;
    private final Set<Integer> warned = new HashSet<>();

    public void toggle(MinecraftClient mc) {
        enabled = !enabled;
        look = null;
        homeTimer = -1;
        noObsidian = wait = 0;
        lastWorld = mc.world;
        release(mc);
        say(mc, enabled ? "start" : "stop");
    }

    public void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) return;
        checkDurability(mc);
        if (!enabled) return;
        release(mc);
        look = null;
        if (mc.world != lastWorld) { lastWorld = mc.world; homeTimer = -1; noObsidian = 0; wait = 40; }
        if (wait > 0) { wait--; return; }
        if (homeTimer >= 0) { homeMenu(mc); return; }
        if (mc.currentScreen != null) return;
        if (mc.world.getRegistryKey() == World.NETHER) mine(mc);
        else enterPortal(mc);
    }

    private void enterPortal(MinecraftClient mc) {
        if (mc.world.getBlockState(mc.player.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) return; // stoi i czeka
        BlockPos portal = nearest(mc, 20, pos -> mc.world.getBlockState(pos).isOf(Blocks.NETHER_PORTAL));
        if (portal == null) return;
        Vec3d c = Vec3d.ofCenter(portal);
        look = new Vec3d(c.x, mc.player.getEyeY(), c.z);
        walk(mc);
    }

    private void mine(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        BlockPos target = nearest(mc, 12, pos -> mc.world.getBlockState(pos).isOf(Blocks.OBSIDIAN) && !isFrame(mc, pos));
        boolean reach = target != null && p.getEyePos().distanceTo(Vec3d.ofCenter(target)) < 4.3 && visible(mc, target);
        if (!reach) {
            List<ItemEntity> drops = mc.world.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(6, 2, 6),
                    e -> e.getStack().isOf(Items.OBSIDIAN));
            if (!drops.isEmpty()) { look = drops.get(0).getPos().add(0, 1, 0); walk(mc); return; }
        }
        if (target == null) {
            if (++noObsidian > 100) { // 5 s bez obsydianu -> do domu
                p.networkHandler.sendChatCommand("home");
                homeTimer = 0;
                noObsidian = 0;
            }
            return;
        }
        noObsidian = 0;
        look = Vec3d.ofCenter(target);
        if (!reach) { walk(mc); return; }
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getStack(i).isIn(ItemTags.PICKAXES)) { p.getInventory().selectedSlot = i; break; }
        }
        HitResult hit = mc.crosshairTarget;
        if (hit instanceof BlockHitResult b && b.getBlockPos().equals(target)) mc.options.attackKey.setPressed(true);
    }

    private void homeMenu(MinecraftClient mc) {
        homeTimer++;
        if (homeTimer > 20 && homeTimer % 10 == 0 && mc.currentScreen instanceof HandledScreen<?> screen) {
            for (Slot s : screen.getScreenHandler().slots) {
                if (s.inventory != mc.player.getInventory() && s.getStack().isOf(Items.OBSIDIAN)) {
                    mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, s.id, 0, SlotActionType.PICKUP, mc.player);
                    homeTimer = 100; // czekaj na teleport
                    return;
                }
            }
        }
        // teleport w obrebie tego samego swiata nie zmienia mc.world
        if (homeTimer > 300) {
            homeTimer = -1;
            if (mc.currentScreen != null) mc.player.closeHandledScreen();
        }
    }

    private boolean isFrame(MinecraftClient mc, BlockPos pos) {
        for (BlockPos n : BlockPos.iterate(pos.add(-1, -1, -1), pos.add(1, 1, 1)))
            if (mc.world.getBlockState(n).isOf(Blocks.NETHER_PORTAL)) return true;
        return false;
    }

    private BlockPos nearest(MinecraftClient mc, int r, java.util.function.Predicate<BlockPos> test) {
        BlockPos o = mc.player.getBlockPos(), best = null;
        for (BlockPos pos : BlockPos.iterate(o.add(-r, -2, -r), o.add(r, 4, r)))
            if (test.test(pos) && (best == null || pos.getSquaredDistance(o) < best.getSquaredDistance(o)))
                best = pos.toImmutable();
        return best;
    }

    private boolean visible(MinecraftClient mc, BlockPos pos) {
        BlockHitResult h = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), Vec3d.ofCenter(pos),
                RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        return h.getBlockPos().equals(pos);
    }

    private void walk(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        Vec3d d = look.subtract(p.getPos());
        float want = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        if (Math.abs(MathHelper.wrapDegrees(want - p.getYaw())) > 25) return; // najpierw sie obroc
        Vec3d step = new Vec3d(d.x, 0, d.z).normalize().multiply(0.8);
        BlockPos ahead = BlockPos.ofFloored(p.getPos().add(step));
        boolean floor = false;
        for (int i = 0; i <= 3 && !floor; i++) {
            BlockPos b = ahead.down(i);
            if (mc.world.getFluidState(b).isIn(FluidTags.LAVA)) return; // lawa - stoj
            floor = !mc.world.getBlockState(b).getCollisionShape(mc.world, b).isEmpty();
        }
        if (!floor) return;
        mc.options.forwardKey.setPressed(true);
        if (p.horizontalCollision) mc.options.jumpKey.setPressed(true);
    }

    /** Plynna kamera - liczona co klatke. */
    public void frame(MinecraftClient mc) {
        long now = System.nanoTime();
        float dt = Math.min((now - lastFrame) / 1e9f, 0.05f);
        lastFrame = now;
        if (!enabled || look == null || mc.player == null || mc.currentScreen != null) return;
        Vec3d d = look.subtract(mc.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        float k = Config.smooth ? 1 - (float) Math.exp(-9 * dt) : 1;
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * k);
        mc.player.setPitch(mc.player.getPitch() + (pitch - mc.player.getPitch()) * k);
    }

    private void checkDurability(MinecraftClient mc) {
        var inv = mc.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            boolean tool = s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.PICKAXES);
            int left = s.getMaxDamage() - s.getDamage();
            if (!tool || !s.isDamageable() || left > 10) { warned.remove(i); continue; }
            if (!warned.add(i)) continue;
            String msg = s.getName().getString() + ": zostalo " + left + " uzyc!";
            say(mc, msg);
            ntfy(msg);
            if (enabled && Config.stopOnLow) toggle(mc);
        }
    }

    public static void ntfy(String msg) {
        if (!Config.notify || !Config.topic.matches("[A-Za-z0-9_-]{1,64}")) return;
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://ntfy.sh/" + Config.topic))
                .header("Title", "ObsiLoop").POST(HttpRequest.BodyPublishers.ofString(msg)).build();
        HttpClient.newHttpClient().sendAsync(req, HttpResponse.BodyHandlers.discarding());
    }

    private void release(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.attackKey.setPressed(false);
    }

    private void say(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("§bObsiLoop: §f" + s), false);
    }
}
