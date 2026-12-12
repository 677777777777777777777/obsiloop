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
import net.minecraft.state.property.Properties;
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
    private int wait, noObsidian, homeTimer = -1, exitTicks, stuck;
    private BlockPos anchor, current;
    private Vec3d exit;
    private boolean eating, noSteakWarned;
    private final Set<BlockPos> skipped = new HashSet<>();
    private World lastWorld;
    private final Set<Integer> warned = new HashSet<>();

    public void toggle(MinecraftClient mc) {
        enabled = !enabled;
        look = null;
        homeTimer = -1;
        noObsidian = wait = 0;
        anchor = null;
        eating = false;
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
        if (mc.world != lastWorld) { lastWorld = mc.world; homeTimer = -1; noObsidian = 0; anchor = null; wait = 40; }
        if (wait > 0) { wait--; return; }
        if (mc.currentScreen == null && eat(mc)) return;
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

    /** Je steaka przy malym glodzie (<= 7 udek) albo malym HP (<= 6 serc). */
    private boolean eat(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        int food = p.getHungerManager().getFoodLevel();
        boolean need = food <= 14 || (p.getHealth() <= 12 && food < 20);
        if (!need) { eating = false; return false; }
        for (int i = 0; i < 9; i++) {
            if (!p.getInventory().getStack(i).isOf(Items.COOKED_BEEF)) continue;
            p.getInventory().selectedSlot = i;
            mc.options.useKey.setPressed(true);
            eating = true;
            noSteakWarned = false;
            return true;
        }
        if (!noSteakWarned) {
            noSteakWarned = true;
            say(mc, "brak steakow w pasku!");
            ntfy("Skonczyly sie steaki!");
        }
        return false;
    }

    /** Po wejsciu do netheru: zapamietaj portal i wyznacz punkt 2 kratki przed nim. */
    private void arrive(MinecraftClient mc) {
        BlockPos portal = nearest(mc, 4, pos -> mc.world.getBlockState(pos).isOf(Blocks.NETHER_PORTAL));
        anchor = portal != null ? portal : mc.player.getBlockPos();
        exit = null;
        exitTicks = stuck = 0;
        current = null;
        skipped.clear();
        if (portal == null) return;
        Direction.Axis axis = mc.world.getBlockState(portal).get(Properties.HORIZONTAL_AXIS);
        Vec3d side = axis == Direction.Axis.X ? new Vec3d(0, 0, 1) : new Vec3d(1, 0, 0);
        if (mc.player.getRotationVector().dotProduct(side) < 0) side = side.multiply(-1);
        if (mc.world.getBlockState(BlockPos.ofFloored(Vec3d.ofCenter(anchor).add(side.multiply(2)).add(0, -1.5, 0))).isAir())
            side = side.multiply(-1);
        Vec3d pos = mc.player.getPos();
        exit = axis == Direction.Axis.X
                ? new Vec3d(pos.x, pos.y, anchor.getZ() + 0.5 + side.z * 2)
                : new Vec3d(anchor.getX() + 0.5 + side.x * 2, pos.y, pos.z);
    }

    private void mine(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (anchor == null) arrive(mc);
        if (exit != null) {
            if (Math.hypot(exit.x - p.getX(), exit.z - p.getZ()) > 0.35 && ++exitTicks < 80) {
                look = new Vec3d(exit.x, p.getEyeY(), exit.z);
                walk(mc);
                return;
            }
            exit = null;
        }
        // caly obsydian w promieniu 5 od portalu (rama tez), od gory
        BlockPos target = null, far = null;
        Vec3d aim = null;
        for (BlockPos it : BlockPos.iterate(anchor.add(-5, -2, -5), anchor.add(5, 5, 5))) {
            if (!mc.world.getBlockState(it).isOf(Blocks.OBSIDIAN) || skipped.contains(it)) continue;
            BlockPos pos = it.toImmutable();
            Vec3d point = p.getEyePos().distanceTo(Vec3d.ofCenter(pos)) < 5 ? visiblePoint(mc, pos) : null;
            if (point != null && p.getEyePos().distanceTo(point) < 4.4) {
                if (target == null || pos.equals(current) || (!target.equals(current) && pos.getY() > target.getY())) {
                    target = pos;
                    aim = point;
                }
            } else if (far == null || pos.getSquaredDistance(p.getBlockPos()) < far.getSquaredDistance(p.getBlockPos())) {
                far = pos;
            }
        }
        if (target != null) {
            stuck = target.equals(current) ? stuck + 1 : 0;
            current = target;
            if (stuck > 400) skipped.add(target);
            noObsidian = 0;
            look = aim;
            for (int i = 0; i < 9; i++) {
                if (p.getInventory().getStack(i).isIn(ItemTags.PICKAXES)) { p.getInventory().selectedSlot = i; break; }
            }
            if (mc.crosshairTarget instanceof BlockHitResult b && b.getBlockPos().equals(target))
                mc.options.attackKey.setPressed(true);
            return;
        }
        noObsidian++;
        List<ItemEntity> drops = mc.world.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(6, 3, 6),
                e -> e.getStack().isOf(Items.OBSIDIAN));
        if (!drops.isEmpty() && noObsidian < 100) { look = drops.get(0).getPos().add(0, 1, 0); walk(mc); return; }
        if (far != null && noObsidian < 100) { look = Vec3d.ofCenter(far); walk(mc); return; }
        if (noObsidian > 20) {
            p.networkHandler.sendChatCommand("home");
            homeTimer = 0;
            noObsidian = 0;
        }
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

    private BlockPos nearest(MinecraftClient mc, int r, java.util.function.Predicate<BlockPos> test) {
        BlockPos o = mc.player.getBlockPos(), best = null;
        for (BlockPos pos : BlockPos.iterate(o.add(-r, -2, -r), o.add(r, 4, r)))
            if (test.test(pos) && (best == null || pos.getSquaredDistance(o) < best.getSquaredDistance(o)))
                best = pos.toImmutable();
        return best;
    }

    /** Punkt bloku, ktory widac z oczu (srodek albo ktoras sciana), null gdy zasloniety. */
    private Vec3d visiblePoint(MinecraftClient mc, BlockPos pos) {
        Vec3d c = Vec3d.ofCenter(pos);
        for (Direction d : new Direction[]{null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Vec3d point = d == null ? c : c.add(d.getOffsetX() * 0.45, d.getOffsetY() * 0.45, d.getOffsetZ() * 0.45);
            BlockHitResult h = mc.world.raycast(new RaycastContext(mc.player.getEyePos(), point,
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
            if (h.getType() == HitResult.Type.BLOCK && h.getBlockPos().equals(pos)) return point;
        }
        return null;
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
        mc.options.useKey.setPressed(false);
    }

    private void say(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("§bObsiLoop: §f" + s), false);
    }
}
